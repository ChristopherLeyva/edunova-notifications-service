package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import reactor.core.publisher.Mono;

/** Adds academic data only to children already authorized by the conversation context. */
public interface EnrichConversationAcademicContextUseCase {
    Mono<ConversationContextResult> enrich(ConversationContextResult context);
}
