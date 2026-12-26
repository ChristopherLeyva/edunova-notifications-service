package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.BroadcastMessageEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;
import reactor.core.publisher.Mono;

@Repository
public interface NotificationBroadcastMessageRepository extends ReactiveCrudRepository<BroadcastMessageEntity, UUID> {
    Mono<BroadcastMessageEntity> findByTenantIdAndSenderUserIdAndIdempotencyKey(UUID tenantId, UUID senderUserId, String idempotencyKey);
}
