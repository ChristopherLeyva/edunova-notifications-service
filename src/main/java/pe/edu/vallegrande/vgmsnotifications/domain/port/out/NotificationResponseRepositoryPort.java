package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

public interface NotificationResponseRepositoryPort {
    Mono<NotificationReply> save(NotificationReply response);
    Flux<NotificationReply> findByTenantIdAndNotificationId(UUID tenantId, UUID notificationId);
    Mono<Long> countByTenantIdAndNotificationId(UUID tenantId, UUID notificationId);
    Mono<Boolean> existsByTenantIdAndNotificationIdAndResponderUserId(UUID tenantId, UUID notificationId, UUID userId);
}
