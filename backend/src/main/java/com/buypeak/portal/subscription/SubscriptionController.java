package com.buypeak.portal.subscription;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.buypeak.portal.auth.AuthService;
import com.buypeak.portal.subscription.PagesSubscriptions.RemoteSubscription;
import com.buypeak.portal.subscription.SubscriptionService.AdminResult;
import com.buypeak.portal.subscription.SubscriptionService.Change;

@RestController
class SubscriptionController {
    private final AuthService auth;
    private final SubscriptionService subscriptions;

    SubscriptionController(AuthService auth, SubscriptionService subscriptions) {
        this.auth = auth;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/api/subscription")
    RemoteSubscription mine(HttpServletRequest request) {
        return subscriptions.forUser(auth.requireUser(request).id());
    }

    @GetMapping("/api/admin/subscriptions")
    AdminResult lookup(@RequestParam String email, HttpServletRequest request) {
        auth.requireAdmin(request);
        return subscriptions.findByEmail(email);
    }

    @PostMapping("/api/admin/subscriptions")
    AdminResult change(@RequestBody Change input, HttpServletRequest request) {
        auth.requireAdmin(request);
        return subscriptions.change(input);
    }
}
