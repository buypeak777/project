package com.buypeak.portal.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String ASCII = "[\\x21-\\x7E]+";
    private static final String CODE = "[0-9]{6}";
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/codes")
    public ResponseEntity<Void> sendCode(@Valid @RequestBody CodeRequest request) {
        auth.sendCode(request.email(), request.purpose());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<AuthService.UserView> register(@Valid @RequestBody PasswordChange request,
                                                          HttpServletRequest servletRequest) {
        return signedIn(auth.register(request.email(), request.code(), request.password(), servletRequest));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthService.UserView> login(@Valid @RequestBody LoginRequest request,
                                                       HttpServletRequest servletRequest) {
        return signedIn(auth.authenticate(request.email(), request.password(), servletRequest));
    }

    @GetMapping("/me")
    public AuthService.UserView me(HttpServletRequest request) {
        return auth.requireUser(request);
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@Valid @RequestBody PasswordChange request) {
        auth.reset(request.email(), request.code(), request.password());
        return signedOut();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        auth.logout(request);
        return signedOut();
    }

    private ResponseEntity<AuthService.UserView> signedIn(AuthService.Login login) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, auth.sessionCookie(login.token()).toString())
                .body(login.user());
    }

    private ResponseEntity<Void> signedOut() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, auth.clearCookie().toString()).build();
    }

    public record CodeRequest(
            @NotBlank @Size(max = 254) @Email @Pattern(regexp = ASCII) String email,
            @NotNull AuthService.Purpose purpose) {}

    public record LoginRequest(
            @NotBlank @Size(max = 254) @Email @Pattern(regexp = ASCII) String email,
            @NotBlank @Size(max = 72) String password) {}

    public record PasswordChange(
            @NotBlank @Size(max = 254) @Email @Pattern(regexp = ASCII) String email,
            @NotNull @Pattern(regexp = CODE) String code,
            @NotBlank @Size(max = 72) String password) {}
}
