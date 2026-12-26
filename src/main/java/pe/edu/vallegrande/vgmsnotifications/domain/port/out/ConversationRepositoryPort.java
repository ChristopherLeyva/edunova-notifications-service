package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

public interface ConversationRepositoryPort {
    Mono<Conversation> save(Conversation conversation);
    Mono<Conversation> createIfAbsent(UUID creationId, Conversation conversation);
    Mono<Conversation> findById(UUID id);
    Mono<Conversation> findByTenantIdAndId(UUID tenantId, UUID id);
    Mono<Conversation> findByIdForUpdate(UUID id);
    Mono<Conversation> setDeleted(UUID id, UUID actorId, boolean deleted);
    Flux<Conversation> findDeletedByTenantIdAndParticipant(UUID tenantId, UUID userId);
    Mono<Void> refreshMessageSummary(UUID id, UUID actorId);
    Flux<Conversation> findByParticipant(UUID userId);
    Mono<Conversation> findDirectBetween(UUID userA, UUID userB);

    Flux<Conversation> findByTenantIdAndParticipant(UUID tenantId, UUID userId);
    Mono<Conversation> findDirectBetween(UUID tenantId, UUID userA, UUID userB);
}
