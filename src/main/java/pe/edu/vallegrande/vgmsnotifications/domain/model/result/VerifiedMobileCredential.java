package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.time.Instant;
import java.util.UUID;

/** Identity bound to a cryptographically verified mobile credential. */
public record VerifiedMobileCredential(UUID userId, UUID sessionId, UUID deviceId,
                                      Instant issuedAt, Instant expiresAt) { }
