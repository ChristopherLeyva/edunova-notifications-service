package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.dto;

import java.time.Instant;
import java.util.UUID;

public record MobileTokenClaims(UUID userId, UUID deviceId, UUID sessionId, String deviceName,
                                Instant issuedAt, Instant expiresAt) { }
