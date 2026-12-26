package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.UUID;

/** Possession proof scoped to one pre-authentication request and its verified owner. */
public interface MobileAccessProofClientPort {
    String issue(UUID requestId, UUID userId, String deviceId);
    boolean matches(String proof, UUID requestId, UUID userId, String deviceId);
}
