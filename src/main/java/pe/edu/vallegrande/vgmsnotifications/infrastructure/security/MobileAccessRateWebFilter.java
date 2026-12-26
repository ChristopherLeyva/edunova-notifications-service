package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** Bounds anonymous mobile requests independently of client-supplied forwarding headers. */
final class MobileAccessRateWebFilter implements WebFilter {
    private static final String ACCESS = "/api/v1/mobile/auth/access-requests";
    private static final int MAX_PEERS = 4096;
    private static final int STATUS_CHECKS_PER_MINUTE = 1800;
    private static final int AUTH_ATTEMPTS_PER_MINUTE = 300;
    private static final int SECONDS_PER_MINUTE = 60;
    private final Map<String, Integer> attempts = new HashMap<>();
    private long minute = -1;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        boolean status = path.startsWith(ACCESS + "/") && path.endsWith("/status");
        boolean enter = path.startsWith(ACCESS + "/") && path.endsWith("/enter");
        if (!status && !enter && !path.equals(ACCESS) && !path.equals("/api/v1/mobile/auth/refresh")) {
            return chain.filter(exchange);
        }
        var remote = exchange.getRequest().getRemoteAddress();
        String peer = remote == null ? "unknown" : remote.getHostString();
        // The gateway is usually the direct peer, so this is a backstop above its per-IP limit.
        if (allow(peer + (status ? ":status" : ":auth"), status ? STATUS_CHECKS_PER_MINUTE : AUTH_ATTEMPTS_PER_MINUTE)) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(SECONDS_PER_MINUTE));
        return exchange.getResponse().setComplete();
    }

    private synchronized boolean allow(String key, int limit) {
        long now = Instant.now().getEpochSecond() / SECONDS_PER_MINUTE;
        if (now != minute) {
            attempts.clear();
            minute = now;
        }
        Integer previous = attempts.get(key);
        if (previous == null && attempts.size() >= MAX_PEERS) return false;
        int count = previous == null ? 0 : previous;
        if (count >= limit) return false;
        attempts.put(key, count + 1);
        return true;
    }
}
