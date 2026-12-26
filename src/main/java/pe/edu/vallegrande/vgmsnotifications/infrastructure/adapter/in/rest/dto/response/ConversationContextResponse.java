package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.List;
import java.util.UUID;

public record ConversationContextResponse(UUID conversationId, InstitutionContextResponse institution,
        List<ConversationParticipantResponse> participants) { }
