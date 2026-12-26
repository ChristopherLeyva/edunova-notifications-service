package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationEventResponse(UUID id, String eventType, String sourceService,
        String payload, String status, Integer retryCount, Integer maxRetries,
        LocalDateTime nextRetryAt, LocalDateTime processedAt, String errorMessage,
        UUID tenantId, LocalDateTime createdAt) {
}
