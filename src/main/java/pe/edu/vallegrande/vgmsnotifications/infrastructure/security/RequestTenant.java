package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import reactor.core.publisher.Mono;

import java.util.Optional;
import java.util.UUID;

public final class RequestTenant {

    public static final String KEY = pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort.CONTEXT_KEY;

    private RequestTenant() {}

    /**
     * Contexto completo de tenant de la peticion en curso.
     */
    public static Mono<Optional<UUID>> getCurrentTenantId() {
        return Mono.deferContextual(ctx -> {
            if (!ctx.hasKey(KEY)) {
                return Mono.just(Optional.empty());
            }
            Object value = ctx.get(KEY);
            if (value instanceof UUID tenantId) {
                return Mono.just(Optional.of(tenantId));
            }
            return Mono.just(Optional.empty());
        });
    }

    public static Mono<UUID> requireCurrentTenantId() {
        return getCurrentTenantId().flatMap(value -> Mono.justOrEmpty(value))
                .switchIfEmpty(Mono.error(new org.springframework.security.access.AccessDeniedException(
                        "A verified institution is required")));
    }
}
