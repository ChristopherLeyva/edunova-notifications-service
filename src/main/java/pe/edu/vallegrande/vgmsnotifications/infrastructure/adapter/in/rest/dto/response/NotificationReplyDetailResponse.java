package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationReplyDetailResponse(UUID id, UUID notificationId, UUID responderUserId,
        String responseType, String responseText, UUID tenantId, LocalDateTime createdAt) {
}
