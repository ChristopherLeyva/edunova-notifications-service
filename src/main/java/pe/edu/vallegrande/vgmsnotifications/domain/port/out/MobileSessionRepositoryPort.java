package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileSessionRepositoryPort {
    Mono<MobileSession> save(MobileSession session);
    Mono<MobileSession> findByRefreshToken(String refreshToken);
    Mono<MobileSession> findByIdAndUserId(UUID id, UUID userId);
    Flux<MobileSession> findActiveByUserId(UUID userId);
    Mono<Void> deactivateByDeviceIdAndUserId(UUID deviceId, UUID userId);
}
