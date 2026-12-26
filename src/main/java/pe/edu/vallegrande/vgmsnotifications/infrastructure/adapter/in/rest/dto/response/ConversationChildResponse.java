package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.UUID;

public record ConversationChildResponse(UUID id, String fullName, String gender, String kinshipType, boolean primary,
        StudentAcademicContextResponse academic) { }
