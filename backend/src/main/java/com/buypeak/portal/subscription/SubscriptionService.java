package com.buypeak.portal.subscription;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.buypeak.portal.subscription.PagesSubscriptions.RemoteSubscription;

@Service
class SubscriptionService {
    private static final Set<String> ACTIONS = Set.of("issue", "bind", "renew", "revoke", "restore");
    private final SubscriptionMapper mapper;
    private final PagesSubscriptions pages;

    record AdminResult(String email, RemoteSubscription subscription) {}
    record Change(String email, String action, Integer days, String id, String requestId) {}

    SubscriptionService(SubscriptionMapper mapper, PagesSubscriptions pages) {
        this.mapper = mapper;
        this.pages = pages;
    }

    RemoteSubscription forUser(long userId) {
        String id = mapper.findBinding(userId);
        return id == null ? RemoteSubscription.pending() : pages.lookup(id);
    }

    AdminResult findByEmail(String input) {
        String email = email(input);
        Long userId = mapper.findUser(email);
        if (userId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该邮箱尚未注册");
        return new AdminResult(email, forUser(userId));
    }

    @Transactional
    public AdminResult change(Change change) {
        String email = email(change.email());
        String action = change.action();
        if (action == null || !ACTIONS.contains(action)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效的订阅操作");
        }
        Long userId = mapper.lockUser(email);
        if (userId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该邮箱尚未注册");
        String existing = mapper.findBinding(userId);
        if ("issue".equals(action) || "bind".equals(action)) {
            RemoteSubscription newBinding = assign(change, action, userId, existing);
            return new AdminResult(email, newBinding);
        }
        if (existing == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "请先为该用户开通订阅");
        Integer days = "renew".equals(action) ? days(change.days()) : null;
        String requestId = change.requestId() == null ? UUID.randomUUID().toString() : uuid(change.requestId());
        return new AdminResult(email, pages.act(existing, action, days, requestId));
    }

    private RemoteSubscription assign(Change change, String action, long userId, String existing) {
        boolean issue = "issue".equals(action);
        if (issue && existing != null) return pages.lookup(existing);
        String target = change.id() == null ? "" : change.id().strip();
        RemoteSubscription subscription = issue ? pages.issue(userId, days(change.days()))
                : target.contains("://") ? pages.lookupClaim(target) : pages.lookup(uuid(target));
        if (existing != null) {
            if (existing.equals(subscription.id())) return subscription;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该账号已绑定其他订阅");
        }
        try {
            mapper.bind(userId, subscription.id());
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该订阅已绑定其他账号");
        }
        return subscription;
    }

    private static int days(Integer value) {
        if (value == null || value < 1 || value > 3650) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "有效天数须为 1 至 3650");
        }
        return value;
    }

    private static String uuid(String value) {
        if (value == null || !value.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "订阅编号或请求编号格式无效");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private static String email(String value) {
        String normalized = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !normalized.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效邮箱");
        }
        return normalized;
    }
}
