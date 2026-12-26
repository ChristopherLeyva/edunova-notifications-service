package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.List;
import java.util.UUID;

public record ConversationParticipant(UUID id, String firstName, String lastName, String fullName,
        String role, String gender, boolean active, List<ConversationChild> children) { }
