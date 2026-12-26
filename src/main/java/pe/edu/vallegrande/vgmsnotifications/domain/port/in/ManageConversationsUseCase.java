package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

public interface ManageConversationsUseCase {
    default Mono<Conversation> createConversation(String title, String type, UUID createdBy, UUID[] participants) {
        return createConversation(title, type, createdBy, participants, null);
    }
    Mono<Conversation> createConversation(String title, String type, UUID createdBy, UUID[] participants, String idempotencyKey);
    Mono<Conversation> getConversation(UUID id, UUID actorUserId);
    Flux<Conversation> listConversations(UUID userId, boolean deleted);
    default Flux<Conversation> listConversations(UUID userId, String deleted) {
        return listConversations(userId, deleted, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }
    Flux<Conversation> listConversations(UUID userId, String deleted, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window);
    Mono<ConversationMessage> sendMessage(UUID conversationId, UUID senderUserId, String body);
    Flux<ConversationMessage> listMessages(UUID conversationId, UUID actorUserId, boolean deleted);
    Flux<ConversationMessage> listMessages(UUID conversationId, UUID actorUserId, String deleted);
    Mono<Void> markMessagesRead(UUID conversationId, UUID userId);
    Mono<Void> pinConversation(UUID conversationId, Boolean pinned, UUID actorUserId);
    Mono<Void> deleteConversation(UUID id, UUID actorUserId);
    Mono<Conversation> updateConversation(UUID id, String title, UUID actorUserId);
    Mono<Conversation> restoreConversation(UUID id, UUID actorUserId);
    Mono<ConversationMessage> editMessage(UUID conversationId, UUID messageId, String body);
    Mono<Void> deleteMessage(UUID conversationId, UUID messageId, UUID actorUserId);
    Mono<ConversationMessage> restoreMessage(UUID conversationId, UUID messageId, UUID actorUserId);
}
