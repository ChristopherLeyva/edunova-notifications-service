package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileAccessRequestRepositoryPort {
    Mono<MobileAccess> save(MobileAccess request);
    Mono<MobileAccess> findById(UUID id);
    Mono<Boolean> consumeApproved(UUID id);
    Flux<MobileAccess> findByStatus(String status);
    Flux<MobileAccess> findByStatusAndInstitution(String status, UUID institutionId);
    Mono<Void> expirePendingByDeviceId(String deviceId);
    Mono<Void> closeActiveSessionsByUserId(UUID userId);
}
