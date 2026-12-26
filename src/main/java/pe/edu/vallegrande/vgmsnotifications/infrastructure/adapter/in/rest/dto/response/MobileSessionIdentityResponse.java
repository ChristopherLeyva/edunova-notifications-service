package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MobileSessionIdentityResponse(UUID userId, UUID tenantId, UUID sessionId, UUID deviceId,
        Instant issuedAt, Instant expiresAt, String role) { }
