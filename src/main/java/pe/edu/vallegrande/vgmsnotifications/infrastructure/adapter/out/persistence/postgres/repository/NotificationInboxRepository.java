package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationInboxEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface NotificationInboxRepository extends ReactiveCrudRepository<NotificationInboxEntity, UUID> {

    Mono<NotificationInboxEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Mono<NotificationInboxEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
