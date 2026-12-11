package com.buypeak.portal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

@Component
public class ApiRequestFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");
    private final URI portalOrigin;

    public ApiRequestFilter(@Value("${portal.origin}") String portalOrigin) {
        this.portalOrigin = URI.create(portalOrigin);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        if (!SAFE.contains(request.getMethod()) && invalidOrigin(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"请求来源无效。\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean invalidOrigin(HttpServletRequest request) {
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if ("cross-site".equals(fetchSite)) return true;
        String origin = request.getHeader("Origin");
        if (origin == null) return false;
        try {
            URI supplied = URI.create(origin);
            return !(supplied.equals(portalOrigin) || supplied.equals(requestOrigin(request)));
        } catch (IllegalArgumentException exception) {
            return true;
        }
    }

    private static URI requestOrigin(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = "https".equals(scheme) ? port == 443 : port == 80;
        return URI.create(scheme + "://" + request.getServerName() + (defaultPort ? "" : ":" + port));
    }
}
