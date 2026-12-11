package com.buypeak.portal.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class AuthService {
    enum Purpose { REGISTER, RESET }
    public record UserView(long id, String email, boolean admin) {}
    record Login(UserView user, String token) {}
    private record EmailCode(String nonce, String text, boolean send) {}

    private static final String COOKIE = "portal_session";
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{64}");
    private static final Duration SESSION_AGE = Duration.ofHours(12);
    private static final long CODE_AGE = Duration.ofMinutes(10).toMillis();
    private static final long RESEND_DELAY = Duration.ofMinutes(1).toMillis();
    private static final long SEND_WINDOW = Duration.ofHours(1).toMillis();
    private static final int MAX_CODES_PER_WINDOW = 5;
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String dummyHash = passwords.encode("unused dummy password for login");
    private final AuthMapper mapper;
    private final JavaMailSender mail;
    private final TransactionTemplate transactions;
    private final SecretKeySpec authKey;
    private final String adminEmail;
    private final String mailFrom;
    private final boolean secureCookie;

    public AuthService(AuthMapper mapper, JavaMailSender mail, TransactionTemplate transactions,
                       @Value("${portal.auth-secret}") String authSecret,
                       @Value("${portal.admin-email}") String adminEmail,
                       @Value("${portal.mail-from}") String mailFrom,
                       @Value("${portal.cookie-secure}") boolean secureCookie) {
        byte[] key = authSecret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalArgumentException("PORTAL_AUTH_SECRET must be at least 32 bytes");
        }
        this.mapper = mapper;
        this.mail = mail;
        this.transactions = transactions;
        this.authKey = new SecretKeySpec(key, "HmacSHA256");
        this.adminEmail = normalize(adminEmail);
        this.mailFrom = mailFrom;
        this.secureCookie = secureCookie;
    }

    void sendCode(String suppliedEmail, Purpose purpose) {
        String email = normalize(suppliedEmail);
        EmailCode code = transactions.execute(status -> issueCode(email, purpose));
        if (code == null || !code.send()) return;
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            if (!mailFrom.isBlank()) message.setFrom(mailFrom);
            message.setTo(email);
            message.setSubject(purpose == Purpose.REGISTER ? "订阅门户注册验证码" : "订阅门户密码重置验证码");
            message.setText("您的验证码为 " + code.text() + "，10 分钟内有效。");
            mail.send(message);
        } catch (MailException | IllegalArgumentException exception) {
            mapper.invalidateCode(email, purpose.name(), code.nonce());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "暂时无法发送验证码，请稍后再试。");
        }
    }

    private EmailCode issueCode(String email, Purpose purpose) {
        long now = System.currentTimeMillis();
        mapper.ensureCode(email, purpose.name());
        AuthMapper.CodeRow existing = mapper.lockCode(email, purpose.name());
        boolean sameWindow = now - existing.windowStart() < SEND_WINDOW;
        if (now - existing.sentAt() < RESEND_DELAY || sameWindow && existing.windowCount() >= MAX_CODES_PER_WINDOW) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "验证码发送频率过高，请稍后再试。");
        }
        boolean known = mapper.findUser(email) != null;
        boolean deliverable = purpose == Purpose.REGISTER ? !known : known;
        String nonce = randomHex(16);
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        mapper.storeCode(email, purpose.name(), nonce, codeDigest(email, purpose, nonce, code), now,
                deliverable ? now + CODE_AGE : 0,
                sameWindow ? existing.windowStart() : now, sameWindow ? existing.windowCount() + 1 : 1);
        return new EmailCode(nonce, code, deliverable);
    }

    @Transactional(noRollbackFor = InvalidCode.class)
    public Login register(String suppliedEmail, String code, String password, HttpServletRequest request) {
        String email = normalize(suppliedEmail);
        validatePassword(password);
        consumeCode(email, Purpose.REGISTER, code);
        if (mapper.lockUser(email) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该邮箱已注册，请登录。");
        }
        mapper.createUser(email, passwords.encode(password));
        return createSession(mapper.findUser(email), request);
    }

    @Transactional
    public Login authenticate(String suppliedEmail, String password, HttpServletRequest request) {
        AuthMapper.UserRow user = mapper.lockUser(normalize(suppliedEmail));
        String hash = user == null ? dummyHash : user.passwordHash();
        boolean matched = password.getBytes(StandardCharsets.UTF_8).length <= 72 && passwords.matches(password, hash);
        if (!matched || user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "邮箱或密码错误。");
        }
        return createSession(user, request);
    }

    @Transactional(noRollbackFor = InvalidCode.class)
    public void reset(String suppliedEmail, String code, String password) {
        String email = normalize(suppliedEmail);
        validatePassword(password);
        consumeCode(email, Purpose.RESET, code);
        AuthMapper.UserRow user = mapper.lockUser(email);
        if (user == null) throw new InvalidCode();
        mapper.updatePassword(user.id(), passwords.encode(password));
        mapper.deleteUserSessions(user.id());
    }

    private void consumeCode(String email, Purpose purpose, String code) {
        AuthMapper.CodeRow stored = mapper.lockCode(email, purpose.name());
        if (stored == null || stored.expiresAt() <= System.currentTimeMillis() || stored.attempts() >= MAX_ATTEMPTS) {
            throw new InvalidCode();
        }
        String digest = codeDigest(email, purpose, stored.nonce(), code);
        if (!MessageDigest.isEqual(HEX.parseHex(digest), HEX.parseHex(stored.codeHash()))) {
            mapper.recordWrongCode(email, purpose.name());
            throw new InvalidCode();
        }
        mapper.invalidateCode(email, purpose.name(), stored.nonce());
    }

    private Login createSession(AuthMapper.UserRow user, HttpServletRequest request) {
        logout(request);
        String token = randomHex(32);
        mapper.createSession(sessionHash(token), user.id(), System.currentTimeMillis() + SESSION_AGE.toMillis());
        return new Login(view(user), token);
    }

    public UserView requireUser(HttpServletRequest request) {
        String token = sessionToken(request);
        AuthMapper.UserRow user = token == null ? null : mapper.findSession(sessionHash(token), System.currentTimeMillis());
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录。");
        return view(user);
    }

    public UserView requireAdmin(HttpServletRequest request) {
        UserView user = requireUser(request);
        if (!user.admin()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅管理员可执行此操作。");
        return user;
    }

    void logout(HttpServletRequest request) {
        String token = sessionToken(request);
        if (token != null) mapper.deleteSession(sessionHash(token));
    }

    ResponseCookie sessionCookie(String token) {
        return cookie(token, SESSION_AGE);
    }

    ResponseCookie clearCookie() {
        return cookie("", Duration.ZERO);
    }

    private ResponseCookie cookie(String token, Duration maxAge) {
        return ResponseCookie.from(COOKIE, token).path("/").httpOnly(true).secure(secureCookie)
                .sameSite("Lax").maxAge(maxAge).build();
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void purgeExpiredSessions() {
        mapper.purgeSessions(System.currentTimeMillis());
    }

    private UserView view(AuthMapper.UserRow user) {
        return new UserView(user.id(), user.email(), user.email().equals(adminEmail));
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void validatePassword(String password) {
        if (password.codePointCount(0, password.length()) < 10 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码至少需要 10 个字符，长度不得超过 72 字节。");
        }
    }

    private static String sessionToken(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE.equals(cookie.getName()) && TOKEN.matcher(cookie.getValue()).matches()) return cookie.getValue();
        }
        return null;
    }

    private String randomHex(int size) {
        byte[] bytes = new byte[size];
        random.nextBytes(bytes);
        return HEX.formatHex(bytes);
    }

    private String codeDigest(String email, Purpose purpose, String nonce, String code) {
        return keyedHash("code:" + purpose + ":" + email + ":" + nonce + ":" + code);
    }

    private String sessionHash(String token) {
        return keyedHash("session:" + token);
    }

    private String keyedHash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(authKey);
            return HEX.formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Unable to use HMAC", error);
        }
    }

    private static final HexFormat HEX = HexFormat.of();

    private static class InvalidCode extends ResponseStatusException {
        InvalidCode() {
            super(HttpStatus.BAD_REQUEST, "验证码无效或已过期。");
        }
    }
}
