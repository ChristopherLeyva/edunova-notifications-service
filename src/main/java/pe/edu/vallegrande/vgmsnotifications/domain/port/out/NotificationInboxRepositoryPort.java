package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

public interface NotificationInboxRepositoryPort {
    Mono<NotificationInbox> save(NotificationInbox inbox);
    Mono<NotificationInbox> findById(UUID id);
    Mono<Void> lockDeliveryKey(UUID tenantId, String key);
    Mono<NotificationInbox> findByIdempotencyKey(String idempotencyKey);

    // Tenant-aware methods
    Flux<NotificationInbox> findByTenantIdAndRecipientUserIdPaginated(UUID tenantId, UUID recipientUserId, int limit, long offset);
    Mono<Long> countByTenantId(UUID tenantId);
    Mono<Long> countUnreadByTenantId(UUID tenantId);
    Mono<Long> countReadByTenantIdAndDateRange(UUID tenantId, LocalDateTime from, LocalDateTime to);
    Mono<Long> countByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId);
    Mono<Long> countUnreadByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId);
    Mono<Long> countReadByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId);
    Mono<NotificationInbox> markAsReadByTenantIdAndRecipientId(UUID tenantId, UUID recipientUserId, UUID id);
    Mono<Integer> markAllAsReadByTenantIdAndUserId(UUID tenantId, UUID userId);
}
