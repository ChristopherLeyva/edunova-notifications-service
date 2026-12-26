package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.UUID;

/** Estado de la sesión sin exponer su refresh token. */
public record MobileSessionResponse(UUID id, UUID userId, UUID deviceId, String ipAddress,
        String userAgent, @JsonProperty("isActive") boolean active,
        LocalDateTime lastActivityAt, LocalDateTime expiresAt,
        LocalDateTime createdAt, LocalDateTime closedAt) {
}
