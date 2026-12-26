package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.NotificationEventResponse;

@Component
public class NotificationEventRestMapper {
    public NotificationEventResponse toResponse(NotificationEvent event) {
        return new NotificationEventResponse(event.getId(), event.getEventType(), event.getSourceService(),
                event.getPayload(), event.getStatus(), event.getRetryCount(), event.getMaxRetries(),
                event.getNextRetryAt(), event.getProcessedAt(), event.getErrorMessage() == null ? null : "No se pudo procesar el evento",
                event.getTenantId(), event.getCreatedAt());
    }
}
