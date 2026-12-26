package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.time.Instant;
import java.util.Optional;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.DemoParentAccess;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface MobileCredentialsClientPort {
    long accessExpMinutes();
    long refreshTokenExpHours();
    long accessTokenExpMs();
    String issueProof(UUID requestId, UUID userId, String deviceId);
    boolean matchesProof(String proof, UUID requestId, UUID userId, String deviceId);
    Mono<String> issueToken(UUID userId, UUID deviceId, UUID sessionId, String deviceName, Instant issuedAt, Instant expiresAt);

    /** Apoderado de demostración; vacío salvo que la configuración lo active. */
    default Optional<DemoParentAccess> demoParentAccess() { return Optional.empty(); }
}
