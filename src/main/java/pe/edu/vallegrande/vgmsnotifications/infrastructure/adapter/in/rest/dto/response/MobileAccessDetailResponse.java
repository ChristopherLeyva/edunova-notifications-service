package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record MobileAccessDetailResponse(UUID id, UUID userId, @com.fasterxml.jackson.annotation.JsonProperty("dni") String nationalId, String phoneNumber,
        String firstName, String lastName, String status, String deviceId, String deviceName,
        String platform, LocalDateTime createdAt, LocalDateTime expiresAt,
        LocalDateTime decidedAt, UUID decidedBy) {
}
