package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.InboxCounts;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.InboxCountRestResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.InboxEntryResponse;

@Component
public class InboxRestMapper {
    public InboxCountRestResponse toResponse(InboxCounts count) {
        return new InboxCountRestResponse(count.getTotal(), count.getUnread(), count.getRead());
    }

    public InboxEntryResponse toResponse(NotificationInbox model) {
        InboxEntryResponse response = new InboxEntryResponse();
        response.setId(model.getId());
        response.setRecipientUserId(model.getRecipientUserId());
        response.setSenderUserId(model.getSenderUserId());
        response.setStudentId(model.getStudentId());
        response.setNotificationType(model.getNotificationType());
        response.setConversationId(model.getConversationId());
        response.setTitle(model.getTitle());
        response.setBody(model.getBody());
        response.setChannel(model.getChannel());
        response.setCategory(model.getCategory());
        response.setIsRead(model.getIsRead());
        response.setReadAt(model.getReadAt());
        response.setCreatedAt(model.getCreatedAt());
        return response;
    }
}
