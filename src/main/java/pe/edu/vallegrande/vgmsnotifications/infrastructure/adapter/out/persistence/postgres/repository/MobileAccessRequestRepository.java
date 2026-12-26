package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileAccessRequestEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface MobileAccessRequestRepository extends ReactiveCrudRepository<MobileAccessRequestEntity, UUID> {

    @Query("UPDATE mobile_access_requests SET status = 'EXPIRED', expires_at = NOW() "
            + "WHERE id = :id AND status = 'APPROVED' AND expires_at > NOW() RETURNING id")
    Mono<UUID> consumeApproved(UUID id);

    @Query("SELECT * FROM mobile_access_requests WHERE status = :status ORDER BY created_at DESC, id DESC LIMIT " + ListWindow.MAX_LIMIT)
    Flux<MobileAccessRequestEntity> findByStatusOrderByCreatedAtDesc(String status);

    @Query("SELECT * FROM mobile_access_requests WHERE status = :status AND institution_id = :institutionId "
            + "ORDER BY created_at DESC, id DESC LIMIT " + ListWindow.MAX_LIMIT)
    Flux<MobileAccessRequestEntity> findByStatusAndInstitution(String status, UUID institutionId);

    @Query("UPDATE mobile_access_requests SET status = 'EXPIRED', decided_at = NOW() " +
            "WHERE device_id = :deviceId AND status = 'PENDING'")
    Mono<Void> expirePendingByDeviceId(String deviceId);

    @Query("UPDATE mobile_sessions SET is_active = FALSE, closed_at = NOW() " +
            "WHERE user_id = :userId AND is_active = TRUE")
    Mono<Void> closeActiveSessionsByUserId(UUID userId);
}
