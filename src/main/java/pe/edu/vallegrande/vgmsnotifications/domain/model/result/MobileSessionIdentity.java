package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.time.Instant;
import java.util.UUID;

public record MobileSessionIdentity(UUID userId, UUID tenantId, UUID sessionId, UUID deviceId,
                                    Instant issuedAt, Instant expiresAt, String role) { }
