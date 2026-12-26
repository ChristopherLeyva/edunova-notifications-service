package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class MobileSessionPersistenceAdapter implements MobileSessionRepositoryPort {

    private final MobileSessionRepository repo;

    public MobileSessionPersistenceAdapter(MobileSessionRepository repo) {
        this.repo = repo;
    }

    @Override
    public Mono<MobileSession> save(MobileSession session) {
        return repo.save(EntityMapper.toEntity(session)).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileSession> findByRefreshToken(String refreshToken) {
        return repo.findByRefreshToken(refreshToken).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileSession> findByIdAndUserId(UUID id, UUID userId) {
        return repo.findByIdAndUserId(id, userId).map(EntityMapper::toDomain);
    }

    @Override
    public Flux<MobileSession> findActiveByUserId(UUID userId) {
        return repo.findActiveByUserId(userId).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Void> deactivateByDeviceIdAndUserId(UUID deviceId, UUID userId) {
        return repo.deactivateByDeviceIdAndUserId(deviceId, userId);
    }
}
