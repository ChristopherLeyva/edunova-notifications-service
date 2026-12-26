package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Emite un acceso móvil sin exponer al núcleo algoritmos ni formato JWT. */
public interface MobileTokenClientPort {
    Mono<String> issue(UUID userId, UUID deviceId, UUID sessionId, String deviceName,
                       Instant issuedAt, Instant expiresAt);
}
