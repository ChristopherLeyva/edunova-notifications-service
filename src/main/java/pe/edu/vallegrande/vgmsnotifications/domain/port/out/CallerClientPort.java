package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Identidad autenticada requerida por el núcleo, sin Spring Security. */
public interface CallerClientPort {
    record Caller(UUID userId, String role, String tenantId) {
        public boolean hasTenant() {
            return tenantId != null && !tenantId.isBlank();
        }
        public boolean isGlobalAdmin() {
            return "ADMIN".equals(role);
        }
    }
    Mono<Caller> resolve();
    Mono<Caller> resolveWithTenant();
    /** Identidad autenticada; falla si la petición no trae un usuario verificable. */
    Mono<Caller> requireAuthenticated();
}
