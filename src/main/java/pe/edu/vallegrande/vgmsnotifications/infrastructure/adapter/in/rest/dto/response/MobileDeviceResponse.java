package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record MobileDeviceResponse(UUID id, UUID userId, String deviceName, String deviceId,
        String platform, String pushToken, String ipAddress, boolean trusted,
        LocalDateTime firstSeenAt, LocalDateTime lastSeenAt, LocalDateTime createdAt) {
}
