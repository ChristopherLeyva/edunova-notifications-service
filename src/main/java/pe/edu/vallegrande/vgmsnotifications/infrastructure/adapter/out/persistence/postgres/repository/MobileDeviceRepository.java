package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileDeviceEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
/** Global account credentials, isolated by owner rather than institution. */
public interface MobileDeviceRepository extends ReactiveCrudRepository<MobileDeviceEntity, UUID> {
    Mono<MobileDeviceEntity> findByDeviceIdAndUserId(String deviceId, UUID userId);

    /** Alta atómica: si otra petición ya registró el device_id, no inserta y no devuelve fila. */
    @Query("INSERT INTO mobile_devices (id, user_id, device_name, device_id, platform, trusted, "
            + "first_seen_at, last_seen_at, created_at) VALUES (:id, :userId, :deviceName, :deviceId, :platform, "
            + "FALSE, :seenAt, :seenAt, :seenAt) ON CONFLICT (device_id) DO NOTHING RETURNING *")
    Mono<MobileDeviceEntity> insertIfAbsent(UUID id, UUID userId, String deviceName, String deviceId,
            String platform, java.time.LocalDateTime seenAt);

    @Query("SELECT * FROM mobile_devices WHERE device_id = :deviceId")
    Mono<MobileDeviceEntity> findByDeviceId(String deviceId);

    Mono<Boolean> existsByDeviceId(String deviceId);

    Flux<MobileDeviceEntity> findByUserId(UUID userId);

    @Query("SELECT * FROM mobile_devices WHERE id = :id AND user_id = :userId")
    Mono<MobileDeviceEntity> findByIdAndUserId(UUID id, UUID userId);

    @Query("DELETE FROM mobile_devices WHERE id = :id AND user_id = :userId")
    Mono<Void> deleteByIdAndUserId(UUID id, UUID userId);
}
