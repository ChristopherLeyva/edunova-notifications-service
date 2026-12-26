package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.NotificationReplyDetailResponse;

@Component
public class AcknowledgmentRestMapper {
    public NotificationReplyDetailResponse toResponse(NotificationReply response) {
        return new NotificationReplyDetailResponse(response.getId(), response.getNotificationId(),
                response.getResponderUserId(), response.getResponseType(), response.getResponseText(),
                response.getTenantId(), response.getCreatedAt());
    }
}
