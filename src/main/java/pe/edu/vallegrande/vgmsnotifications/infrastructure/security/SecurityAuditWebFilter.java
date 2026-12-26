package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.springframework.http.HttpStatus;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;

/** Audits the committed HTTP outcome, including authentication and authorization rejections. */
public final class SecurityAuditWebFilter implements WebFilter {
    private static final Logger log = LoggerFactory.getLogger(SecurityAuditWebFilter.class);
    private static final String ACTOR = SecurityAuditWebFilter.class.getName() + ".actor";
    private static final String TENANT = SecurityAuditWebFilter.class.getName() + ".tenant";
    private static final String CORRELATION_HEADER = "X-Correlation-ID";
    private static final String SAFE_VALUE = "[a-zA-Z0-9_-]{1,64}";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String supplied = exchange.getRequest().getHeaders().getFirst(CORRELATION_HEADER);
        String correlation = supplied != null && supplied.matches(SAFE_VALUE)
                ? supplied : UUID.randomUUID().toString();
        exchange.getResponse().getHeaders().set(CORRELATION_HEADER, correlation);
        AtomicBoolean logged = new AtomicBoolean();
        exchange.getResponse().beforeCommit(() -> Mono.fromRunnable(() -> {
            if (logged.compareAndSet(false, true)) {
                var status = exchange.getResponse().getStatusCode();
                int code = status == null ? HttpStatus.OK.value() : status.value();
                audit(exchange, correlation, code, code < HttpStatus.BAD_REQUEST.value() ? "success" : "failure");
            }
        }));
        return chain.filter(exchange).doFinally(signal -> {
            if (signal == SignalType.CANCEL && logged.compareAndSet(false, true)) {
                audit(exchange, correlation, 0, "cancelled");
            }
        }).contextWrite(context -> context.put("correlationId", correlation));
    }

    static void captureIdentity(ServerWebExchange exchange, Authentication authentication, UUID tenant) {
        String actor = authentication.getName();
        if (actor != null && actor.matches(SAFE_VALUE)) exchange.getAttributes().put(ACTOR, actor);
        if (tenant != null) exchange.getAttributes().put(TENANT, tenant.toString());
    }

    private void audit(ServerWebExchange exchange, String correlation, int status, String outcome) {
        Object route = exchange.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        java.util.Map<String, String> resourceIds = exchange.getAttribute(
                HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String resource = resourceIds == null ? "none" : resourceIds.entrySet().stream()
                .filter(entry -> entry.getValue().matches("[0-9a-fA-F-]{36}"))
                .map(entry -> entry.getKey() + "=" + entry.getValue()).sorted()
                .collect(java.util.stream.Collectors.joining(","));
        log.info("securityAudit correlationId={} actor={} tenant={} method={} route={} resource={} status={} outcome={}",
                correlation, exchange.getAttributeOrDefault(ACTOR, "anonymous"),
                exchange.getAttributeOrDefault(TENANT, "none"), exchange.getRequest().getMethod(),
                route == null ? "unmatched" : route, resource, status, outcome);
    }
}
