package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.List;
import java.util.UUID;

public record ConversationParticipantResponse(UUID id, String firstName, String lastName, String fullName,
        String role, String gender, boolean active, List<ConversationChildResponse> children) { }
