package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileSessionEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
/** Global account credentials, isolated by owner rather than institution. */
public interface MobileSessionRepository extends ReactiveCrudRepository<MobileSessionEntity, UUID> {
    // La transacción de renovación bloquea la fila hasta rotar el refresh token.
    @Query("SELECT * FROM mobile_sessions WHERE refresh_token = :refreshToken FOR UPDATE")
    Mono<MobileSessionEntity> findByRefreshToken(String refreshToken);

    @Query("SELECT * FROM mobile_sessions WHERE id = :id AND user_id = :userId")
    Mono<MobileSessionEntity> findByIdAndUserId(UUID id, UUID userId);

    @Query("SELECT * FROM mobile_sessions WHERE user_id = :userId AND is_active = TRUE ORDER BY last_activity_at DESC")
    Flux<MobileSessionEntity> findActiveByUserId(UUID userId);

    @Query("UPDATE mobile_sessions SET is_active = FALSE, closed_at = NOW() WHERE device_id = :deviceId AND user_id = :userId AND is_active = TRUE")
    Mono<Void> deactivateByDeviceIdAndUserId(UUID deviceId, UUID userId);
}
