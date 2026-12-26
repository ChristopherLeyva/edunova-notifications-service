package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationMessageResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationLifecycleResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationMessageLifecycleResponse;
import org.springframework.stereotype.Component;

@Component
public class ConversationRestMapper {

    public ConversationResponse toResponse(Conversation conversation) {
        ConversationResponse response = new ConversationResponse();
        copyConversation(conversation, response);
        return response;
    }

    public ConversationLifecycleResponse toLifecycleResponse(Conversation conversation) {
        var response = new ConversationLifecycleResponse();
        copyConversation(conversation, response);
        response.setDeletedAt(conversation.getDeletedAt());
        response.setDeletedBy(conversation.getDeletedBy());
        response.setUpdatedBy(conversation.getUpdatedBy());
        return response;
    }

    private void copyConversation(Conversation conversation, ConversationResponse response) {
        response.setId(conversation.getId());
        response.setTitle(conversation.getTitle());
        response.setType(conversation.getType());
        response.setCreatedBy(conversation.getCreatedBy());
        response.setParticipants(conversation.getParticipants());
        response.setLastMessageAt(conversation.getLastMessageAt());
        response.setLastMessagePreview(conversation.getLastMessagePreview());
        response.setMessageCount(conversation.getMessageCount());
        response.setIsActive(conversation.getIsActive());
        response.setIsPinned(conversation.getIsPinned());
        response.setTenantId(conversation.getTenantId());
        response.setCreatedAt(conversation.getCreatedAt());
        response.setUpdatedAt(conversation.getUpdatedAt());
    }

    public ConversationMessageResponse toResponse(ConversationMessage message) {
        ConversationMessageResponse response = new ConversationMessageResponse();
        copyMessage(message, response);
        return response;
    }

    public ConversationMessageLifecycleResponse toLifecycleResponse(ConversationMessage message) {
        var response = new ConversationMessageLifecycleResponse();
        copyMessage(message, response);
        response.setEditedAt(message.getEditedAt());
        response.setDeletedAt(message.getDeletedAt());
        response.setDeletedBy(message.getDeletedBy());
        response.setSource(message.getSource());
        return response;
    }

    private void copyMessage(ConversationMessage message, ConversationMessageResponse response) {
        response.setId(message.getId());
        response.setConversationId(message.getConversationId());
        response.setSenderUserId(message.getSenderUserId());
        response.setSenderName(message.getSenderName());
        response.setBody(message.getBody());
        response.setIsRead(message.getIsRead());
        response.setReadAt(message.getReadAt());
        response.setTenantId(message.getTenantId());
        response.setCreatedAt(message.getCreatedAt());
    }
}
