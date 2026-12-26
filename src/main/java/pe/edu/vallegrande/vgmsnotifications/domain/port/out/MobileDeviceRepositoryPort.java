package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileDeviceRepositoryPort {
    Mono<MobileDevice> save(MobileDevice device);
    Mono<MobileDevice> findByDeviceIdAndUserId(String deviceId, UUID userId);
    Mono<Boolean> existsByDeviceId(String deviceId);
    /**
     * Registra el dispositivo de forma atómica; si el identificador ya existe (incluida una
     * carrera concurrente), devuelve el dispositivo ya registrado para que el caso de uso decida.
     */
    Mono<MobileDevice> registerIfAbsent(MobileDevice device);
    Flux<MobileDevice> findByUserId(UUID userId);
    Mono<MobileDevice> findByIdAndUserId(UUID id, UUID userId);
    Mono<Void> deleteByIdAndUserId(UUID id, UUID userId);
}
