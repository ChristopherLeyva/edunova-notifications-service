package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.UUID;

public interface NotificationEventRepositoryPort {
    Mono<NotificationEvent> save(NotificationEvent event);
    /** Cross-tenant read reserved for the authenticated ADMIN role. */
    Flux<NotificationEvent> findAllTenantsForGlobalAdmin();
    Flux<NotificationEvent> findPendingForRetry(LocalDateTime now);

    Flux<NotificationEvent> findAllByTenantId(UUID tenantId);
    Flux<NotificationEvent> findPendingForRetryByTenantId(UUID tenantId, LocalDateTime now);
    Mono<Long> countByTenantIdAndStatus(UUID tenantId, String status);
}
