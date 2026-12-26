package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;
import java.util.Optional;
import java.util.UUID;

public class TenantClaimWebFilter implements WebFilter {

    private static final java.util.List<String> SELECTABLE_ROUTES = java.util.List.of(
            "/api/v1/notifications/conversations", "/api/v1/mobile/justifications");
    private final GatewayTrustWebFilter gatewayTrust;

    public TenantClaimWebFilter() {
        this(new GatewayTrustWebFilter());
    }

    public TenantClaimWebFilter(GatewayTrustWebFilter gatewayTrust) {
        this.gatewayTrust = gatewayTrust;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // La selección explícita solo afecta a conversaciones. No se confía en una
        // cabecera de cliente: se parte del JWT o del contexto del gateway verificado.
        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> Mono.justOrEmpty(context.getAuthentication()))
                .filter(Authentication::isAuthenticated)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(authentication -> authentication.isEmpty()
                        ? chain.filter(exchange)
                        : Mono.deferContextual(context -> withTenant(exchange, chain, authentication.get(), context)));
    }

    private Mono<Void> withTenant(ServerWebExchange exchange, WebFilterChain chain, Authentication auth,
                                  reactor.util.context.ContextView context) {
        Optional<UUID> original = originalTenant(exchange, auth, context);
        SecurityAuditWebFilter.captureIdentity(exchange, auth, original.orElse(null));
        Optional<UUID> effective = selectedInstitution(exchange)
                .map(requested -> Optional.of(authorizedSelection(auth, original, requested)))
                .orElse(original);
        if (effective.isEmpty() && requiresTenant(exchange, auth)) {
            return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "Se requiere una institución válida"));
        }
        SecurityAuditWebFilter.captureIdentity(exchange, auth, effective.orElse(null));
        return effective.map(id -> chain.filter(exchange).contextWrite(ctx -> ctx.put(RequestTenant.KEY, id)))
                .orElseGet(() -> chain.filter(exchange));
    }

    /**
     * Sede del JWT, del contexto ya resuelto o, en último lugar, la que el gateway resolvió en
     * vg-ms-user (aceptada solo con el secreto interno). El sub del token no es el id de la base
     * de datos, por eso no se compara con X-User-Id.
     */
    private Optional<UUID> originalTenant(ServerWebExchange exchange, Authentication auth,
                                          reactor.util.context.ContextView context) {
        Optional<UUID> original = tenantFromJwt(auth);
        if (original.isEmpty() && context.hasKey(RequestTenant.KEY)) {
            original = Optional.of(context.get(RequestTenant.KEY));
        }
        return original.isPresent() ? original : Optional.ofNullable(gatewayTrust.trustedTenantId(exchange));
    }

    /** Solo las rutas de conversaciones y justificaciones aceptan elegir institución. */
    private static Optional<String> selectedInstitution(ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        boolean selectable = SELECTABLE_ROUTES.stream()
                .anyMatch(route -> path.equals(route) || path.startsWith(route + "/"));
        return selectable
                ? Optional.ofNullable(exchange.getRequest().getQueryParams().getFirst("institutionId")).filter(value -> !value.isBlank())
                : Optional.empty();
    }

    /** Un administrador puede elegir cualquier sede; el resto, solo la suya. */
    private static UUID authorizedSelection(Authentication auth, Optional<UUID> original, String requested) {
        UUID selected;
        try {
            selected = UUID.fromString(requested);
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "institutionId inválida");
        }
        if (selected.equals(new UUID(0, 0))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "institutionId inválida");
        }
        boolean administrator = auth.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!administrator && original.filter(selected::equals).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Institución no autorizada");
        }
        return selected;
    }

    private boolean requiresTenant(ServerWebExchange exchange, Authentication auth) {
        String path = exchange.getRequest().getPath().value();
        if (path.equals("/api/v1/notifications/deliveries")
                && auth.getAuthorities().stream().anyMatch(a -> "ROLE_GATEWAY".equals(a.getAuthority()))) {
            return false; // The internal producer resolves the institution from the recipient.
        }
        if (HttpMethod.POST.equals(exchange.getRequest().getMethod())
                && path.equals("/api/v1/notifications/events")) return true;
        boolean globalAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (globalAdmin && !path.startsWith("/api/v1/notifications/conversations")
                && !path.startsWith("/api/v1/notifications/inbox") && !path.startsWith("/api/v1/notifications/acknowledgments")) {
            return false;
        }
        return path.equals("/api/v1/notifications/conversations")
                || (path.startsWith("/api/v1/notifications/") && !path.startsWith("/api/v1/notifications/access-requests"))
                || path.startsWith("/api/v1/mobile/justifications") || path.equals("/api/v1/mobile/attendances/summary");
    }

    private Optional<UUID> tenantFromJwt(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)
                || "mobile".equals(jwt.getToken().getClaimAsString("scope"))) {
            return Optional.empty();
        }
        String claim = jwt.getToken().getClaimAsString("tenantId");
        if (claim == null) claim = jwt.getToken().getClaimAsString("tenant_id");
        if (claim == null || claim.isBlank()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(claim)).filter(id -> !id.equals(new UUID(0, 0)));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
