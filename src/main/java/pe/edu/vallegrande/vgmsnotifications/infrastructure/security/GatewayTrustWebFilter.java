package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import javax.crypto.spec.SecretKeySpec;
import java.util.Optional;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

/** Authenticates the trusted gateway only when a configured secret is proven. */
public class GatewayTrustWebFilter implements WebFilter {

    private static final String INTERNAL_HEADER = "X-Internal-Request";
    private static final String INTERNAL_HEADER_VALUE = "gateway";
    private static final String SECRET_HEADER = "X-Internal-Secret";
    private static final String INTROSPECTION_AUTHENTICATED = GatewayTrustWebFilter.class.getName() + ".introspection";

    private final String configuredSecret;
    private final ReactiveJwtDecoder mobileDecoder;

    public GatewayTrustWebFilter() {
        this("");
    }

    public GatewayTrustWebFilter(String configuredSecret) {
        this(configuredSecret, "");
    }

    public GatewayTrustWebFilter(String configuredSecret, String mobileSecret) {
        this.configuredSecret = configuredSecret == null ? "" : configuredSecret.trim();
        mobileDecoder = mobileSecret == null || mobileSecret.isBlank() ? null
                : NimbusReactiveJwtDecoder.withSecretKey(new SecretKeySpec(
                        mobileSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                        .macAlgorithm(MacAlgorithm.HS256).build();
    }

    private boolean trustInternal(ServerWebExchange exchange) {
        String declared = exchange.getRequest().getHeaders().getFirst(INTERNAL_HEADER);
        if (declared == null || !INTERNAL_HEADER_VALUE.equalsIgnoreCase(declared.trim())) {
            return false;
        }
        if (configuredSecret.isEmpty()) {
            return false;
        }
        String provided = exchange.getRequest().getHeaders().getFirst(SECRET_HEADER);
        return provided != null && constantTimeEquals(configuredSecret, provided.trim());
    }

    /** Comparación en tiempo constante (evita timing attacks). */
    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (isIntrospection(exchange.getRequest().getPath().value())
                && !Boolean.TRUE.equals(exchange.getAttribute(INTROSPECTION_AUTHENTICATED))) {
            if (!trustInternal(exchange) || exchange.getRequest().getHeaders().containsKey("Authorization")) {
                exchange.getResponse().setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED);
                return exchange.getResponse().setComplete();
            }
            // This bean also participates in Spring's outer WebFilter chain. Only a
            // server-side attribute preserves the already verified check after headers are stripped.
            exchange.getAttributes().put(INTROSPECTION_AUTHENTICATED, true);
        }
        Mono<Void> forwarded = forward(exchange, chain);
        UUID trustedUserId = trustedUserId(exchange);
        // El id institucional estampado por el gateway se publica para los controles
        // de recurso propio: el sub de Keycloak no siempre coincide con ese id.
        return trustedUserId == null ? forwarded
                : forwarded.contextWrite(ctx -> ctx.put(RequestUser.KEY, trustedUserId));
    }

    /** Id estampado por el gateway, solo cuando el secreto interno esta probado. */
    private UUID trustedUserId(ServerWebExchange exchange) {
        return trustInternal(exchange)
                ? parseId(exchange.getRequest().getHeaders().getFirst("X-User-Id"))
                : null;
    }

    private Mono<Void> forward(ServerWebExchange exchange, WebFilterChain chain) {
        String authorization = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authorization != null) {
            // Legacy Educom credentials are accepted only through the credentialed
            // gateway, which also checks the active session and current parent profile.
            if (!trustInternal(exchange) || mobileDecoder == null || !authorization.startsWith("Bearer ")) {
                return chain.filter(exchange);
            }
            return mobileDecoder.decode(authorization.substring(7))
                    .filter(jwt -> jwt.getExpiresAt() != null && "mobile".equals(jwt.getClaimAsString("scope"))
                            && jwt.getSubject() != null
                            && jwt.getSubject().equals(exchange.getRequest().getHeaders().getFirst("X-User-Id"))
                            && jwt.getClaimAsString("session_id") != null
                            && jwt.getClaimAsString("device_id") != null)
                    .map(Optional::of)
                    .onErrorResume(JwtException.class, ignored -> Mono.just(Optional.empty()))
                    .defaultIfEmpty(Optional.empty())
                    .flatMap(jwt -> jwt.isPresent()
                            ? forwardTrusted(exchange, chain, jwt.get().getSubject(), "PARENT", jwt.get())
                            : chain.filter(exchange));
        }
        if (trustInternal(exchange)) {
            String path = exchange.getRequest().getPath().value();
            HttpMethod method = exchange.getRequest().getMethod();
            if (HttpMethod.POST.equals(method) && ("/api/v1/notifications/deliveries".equals(path)
                    || isIntrospection(path))) {
                return forwardTrusted(exchange, chain, null, "GATEWAY", null);
            }
            if (HttpMethod.GET.equals(method) && "/api/v1/mobile/sessions".equals(path)) {
                String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");
                if (parseId(userId) != null) return forwardTrusted(exchange, chain, userId, "PARENT", null);
            }
        }
        return chain.filter(exchange);
    }

    private Mono<Void> forwardTrusted(ServerWebExchange exchange, WebFilterChain chain, String userId, String role, Jwt mobileToken) {
        UUID tenantId = "GATEWAY".equals(role)
                ? parseId(exchange.getRequest().getHeaders().getFirst("X-Tenant-Id"))
                : trustedTenant(exchange, userId);

        var authorities = JwtRoleConverter.authorities(List.of(role));
        var authentication = mobileToken == null
                ? new UsernamePasswordAuthenticationToken(userId != null ? userId : "gateway", null, authorities)
                : new JwtAuthenticationToken(mobileToken, authorities);

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("Authorization");
                    headers.remove("X-Tenant-Id");
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
                    headers.remove("X-User-Email");
                    headers.remove(SECRET_HEADER);
                })
                .build();

        SecurityAuditWebFilter.captureIdentity(exchange, authentication, tenantId);
        Context ctx = ReactiveSecurityContextHolder.withAuthentication(authentication);
        if (tenantId != null) {
            ctx = ctx.put(RequestTenant.KEY, tenantId);
        }

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .contextWrite(ctx);
    }

    UUID trustedTenant(ServerWebExchange exchange, String subject) {
        if (!trustInternal(exchange) || subject == null
                || !subject.equals(exchange.getRequest().getHeaders().getFirst("X-User-Id"))) return null;
        return parseId(exchange.getRequest().getHeaders().getFirst("X-Tenant-Id"));
    }

    /**
     * Sede que el gateway resolvio en vg-ms-user y estampo en X-Tenant-Id. Solo se
     * acepta con el secreto interno probado: sin sede, un rol de gestion no accede.
     */
    UUID trustedTenantId(ServerWebExchange exchange) {
        return trustInternal(exchange)
                ? parseId(exchange.getRequest().getHeaders().getFirst("X-Tenant-Id"))
                : null;
    }

    private static UUID parseId(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) return null;
        UUID id = UUID.fromString(value);
        return id.equals(new UUID(0, 0)) ? null : id;
    }

    private static boolean isIntrospection(String path) {
        return pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.InternalMobileSessionRest.INTROSPECTION_PATH.equals(path) || pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.InternalMobileSessionRest.LEGACY_INTROSPECTION_PATH.equals(path);
    }
}
