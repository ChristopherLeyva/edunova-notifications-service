package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessRequestRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class MobileAccessRequestPersistenceAdapter implements MobileAccessRequestRepositoryPort {

    private final MobileAccessRequestRepository repo;

    public MobileAccessRequestPersistenceAdapter(MobileAccessRequestRepository repo) {
        this.repo = repo;
    }

    @Override
    public Mono<MobileAccess> save(MobileAccess request) {
        return repo.save(EntityMapper.toEntity(request)).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<MobileAccess> findById(UUID id) {
        return repo.findById(id).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Boolean> consumeApproved(UUID id) {
        return repo.consumeApproved(id).hasElement();
    }

    @Override
    public Flux<MobileAccess> findByStatus(String status) {
        return repo.findByStatusOrderByCreatedAtDesc(status).map(EntityMapper::toDomain);
    }

    @Override
    public Flux<MobileAccess> findByStatusAndInstitution(String status, UUID institutionId) {
        return repo.findByStatusAndInstitution(status, institutionId).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Void> expirePendingByDeviceId(String deviceId) {
        return repo.expirePendingByDeviceId(deviceId);
    }

    @Override
    public Mono<Void> closeActiveSessionsByUserId(UUID userId) {
        return repo.closeActiveSessionsByUserId(userId);
    }
}
