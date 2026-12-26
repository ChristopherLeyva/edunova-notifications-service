package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

public interface ConversationMessageRepositoryPort {
    Mono<ConversationMessage> save(ConversationMessage message);
    Mono<ConversationMessage> findById(UUID conversationId, UUID messageId);
    Mono<ConversationMessage> setDeleted(UUID conversationId, UUID messageId, UUID actorId, boolean deleted);
    Flux<ConversationMessage> findDeletedByConversationId(UUID conversationId);
    Flux<ConversationMessage> findByConversationId(UUID conversationId);
    Mono<Void> markAllAsRead(UUID conversationId, UUID userId);
}
