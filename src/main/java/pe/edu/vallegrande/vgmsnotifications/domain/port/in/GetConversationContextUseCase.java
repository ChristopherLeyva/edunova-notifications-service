package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;
import reactor.core.publisher.Mono;

public interface GetConversationContextUseCase {
    Mono<InstitutionProfile> getCurrentInstitution();
    Mono<ConversationContextResult> getCurrentProfile();
    Mono<ConversationContextResult> getDirectory(String query, int limit);
    Mono<ConversationContextResult> getContext(UUID conversationId);
}
