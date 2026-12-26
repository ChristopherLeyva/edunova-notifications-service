package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

public interface NotificationHistoryRepositoryPort {

    Mono<NotificationHistory> save(NotificationHistory history);
    /** Actualiza estado del envío cuando la cola confirma el resultado del push (history.queue_id). */
    Mono<Void> updateStatusByTenantIdAndQueueId(UUID tenantId, UUID queueId, String status, String channelStatus, String errorMessage);
    /** Cross-tenant read reserved for the authenticated ADMIN role. */
    Flux<NotificationHistory> findAllTenantsForGlobalAdmin(int offset, int limit);
    Mono<Long> countAllTenantsForGlobalAdmin();
    /** Historial limitado a una sede. Sin esto, un director ve la de otros colegios. */
    Flux<NotificationHistory> findByTenantIdPaginated(UUID tenantId, int offset, int limit);
    Mono<Long> countByTenantId(UUID tenantId);

    Flux<NotificationHistory> findByTenantIdAndRecipientIdPaginated(UUID tenantId, UUID recipientId, int offset, int limit);
    Mono<Long> countByTenantIdAndRecipientId(UUID tenantId, UUID recipientId);
    Mono<Long> countByTenantIdAndDateRange(UUID tenantId, LocalDateTime from, LocalDateTime to);
}
