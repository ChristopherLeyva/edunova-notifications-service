package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationHistoryEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

import java.util.UUID;

@Repository
public interface NotificationHistoryRepository extends ReactiveCrudRepository<NotificationHistoryEntity, UUID> {

    @Query("SELECT * FROM notification_history ORDER BY sent_at DESC LIMIT :limit OFFSET :offset")
    Flux<NotificationHistoryEntity> findAllTenantsForGlobalAdmin(@Param("offset") int offset, @Param("limit") int limit);
}
