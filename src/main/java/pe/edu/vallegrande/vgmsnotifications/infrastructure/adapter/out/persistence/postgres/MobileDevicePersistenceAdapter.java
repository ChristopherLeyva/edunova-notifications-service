package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileDeviceRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class MobileDevicePersistenceAdapter implements MobileDeviceRepositoryPort {

    private final MobileDeviceRepository repo;

    public MobileDevicePersistenceAdapter(MobileDeviceRepository repo) {
        this.repo = repo;
    }

    @Override
    public Mono<MobileDevice> save(MobileDevice device) {
        return repo.save(EntityMapper.toEntity(device)).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileDevice> findByDeviceIdAndUserId(String deviceId, UUID userId) {
        return repo.findByDeviceIdAndUserId(deviceId, userId).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileDevice> registerIfAbsent(MobileDevice device) {
        return repo.insertIfAbsent(device.getId(), device.getUserId(), device.getDeviceName(), device.getDeviceId(),
                        device.getPlatform(), device.getCreatedAt())
                .switchIfEmpty(Mono.defer(() -> repo.findByDeviceId(device.getDeviceId())))
                .map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Boolean> existsByDeviceId(String deviceId) {
        return repo.existsByDeviceId(deviceId);
    }

    @Override
    public Flux<MobileDevice> findByUserId(UUID userId) {
        return repo.findByUserId(userId).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileDevice> findByIdAndUserId(UUID id, UUID userId) {
        return repo.findByIdAndUserId(id, userId).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Void> deleteByIdAndUserId(UUID id, UUID userId) {
        return repo.deleteByIdAndUserId(id, userId);
    }
}
