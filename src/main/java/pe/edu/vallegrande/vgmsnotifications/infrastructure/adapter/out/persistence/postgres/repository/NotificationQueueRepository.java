package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationQueueEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

import java.util.UUID;

@Repository
public interface NotificationQueueRepository extends ReactiveCrudRepository<NotificationQueueEntity, UUID> {

    @Query("SELECT * FROM notification_queue WHERE tenant_id IS NOT NULL AND status = :status AND retry_count < max_retries "
            + "AND (next_retry_at IS NULL OR next_retry_at <= NOW()) "
            + "ORDER BY created_at ASC LIMIT :limit")
    Flux<NotificationQueueEntity> findPendingForRetry(String status, int limit);
}
