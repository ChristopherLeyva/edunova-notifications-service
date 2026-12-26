package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface NotificationQueueRepositoryPort {

    Mono<NotificationQueue> save(NotificationQueue queue);
    /** Atomic transition under the caller's transaction; false means no pending work remains. */
    Mono<Boolean> markSentIfPending(java.util.UUID tenantId, java.util.UUID queueId);
    Flux<NotificationQueue> findPendingForRetry(String status, int limit);
}
