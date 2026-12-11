package com.buypeak.portal.subscription;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
class PagesSubscriptions {
    private static final String PATH = "/internal/subscriptions";
    private final RestClient client;
    private final boolean configured;
    private final String namespace;
    private final URI origin;

    record RemoteSubscription(String id, String name, String status, Long expiresAt, String clashUrl, String base64Url) {
        RemoteSubscription asPortalStatus() {
            return new RemoteSubscription(id, name, status.toUpperCase(Locale.ROOT), expiresAt, clashUrl, base64Url);
        }

        static RemoteSubscription pending() {
            return new RemoteSubscription(null, null, "PENDING", null, null, null);
        }
    }

    PagesSubscriptions(
            @Value("${PORTAL_PAGES_URL:http://127.0.0.1:8875}") URI origin,
            @Value("${PORTAL_PAGES_TOKEN:}") String token,
            @Value("${PORTAL_OWNER_NAMESPACE:subscription-portal}") String namespace) {
        if (!namespace.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid PORTAL_OWNER_NAMESPACE");
        }
        if (!validEndpoint(origin)) {
            throw new IllegalArgumentException("PORTAL_PAGES_URL must use HTTPS or local HTTP");
        }
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(factory).baseUrl(origin.toString())
                .defaultHeaders(headers -> headers.setBearerAuth(token)).build();
        this.configured = token.length() >= 32;
        this.namespace = namespace;
        this.origin = origin;
    }

    private static boolean validEndpoint(URI uri) {
        String host = uri.getHost();
        return host != null && uri.getUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                && (uri.getPath().isEmpty() || uri.getPath().equals("/"))
                && ("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                && ("127.0.0.1".equals(host) || "localhost".equals(host))));
    }

    RemoteSubscription lookup(String id) {
        requireConfiguration();
        return read(client.get().uri(PATH + "/{id}", id));
    }

    RemoteSubscription lookupClaim(String address) {
        URI link;
        try {
            link = URI.create(address);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "领取链接格式无效");
        }
        if (!origin.getScheme().equals(link.getScheme()) || !origin.getHost().equalsIgnoreCase(link.getHost())
                || effectivePort(origin) != effectivePort(link) || link.getUserInfo() != null
                || link.getRawQuery() != null || link.getRawFragment() != null
                || !link.getRawPath().matches("/subscription/[a-f0-9]{64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入本订阅站的领取链接");
        }
        requireConfiguration();
        String claim = link.getRawPath().substring("/subscription/".length());
        return read(client.get().uri(builder -> builder.path(PATH).queryParam("claimToken", claim).build()));
    }

    private static int effectivePort(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : ("https".equals(uri.getScheme()) ? 443 : 80);
    }

    RemoteSubscription issue(long userId, int days) {
        requireConfiguration();
        return read(client.post().uri(PATH).body(Map.of(
                "ownerKey", namespace + ":" + userId, "name", "订阅 " + userId, "days", days)));
    }

    RemoteSubscription act(String id, String action, Integer days, String requestId) {
        requireConfiguration();
        Map<String, ?> body = days == null ? Map.of("action", action, "requestId", requestId)
                : Map.of("action", action, "days", days, "requestId", requestId);
        return read(client.post().uri(PATH + "/{id}/actions", id).body(body));
    }

    private void requireConfiguration() {
        if (!configured) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "订阅服务尚未配置");
    }

    private RemoteSubscription read(RestClient.RequestHeadersSpec<?> request) {
        try {
            RemoteSubscription result = request.retrieve().body(RemoteSubscription.class);
            if (result == null || result.id() == null || result.status() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "订阅服务返回无效数据");
            }
            return result.asPortalStatus();
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订阅不存在");
            }
            if (exception.getStatusCode().value() == 409) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "订阅操作已冲突，请刷新后重试");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "订阅服务暂时不可用");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "订阅服务暂时不可用");
        }
    }
}
