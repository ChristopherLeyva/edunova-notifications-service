package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

/** Minimal identity data for a conversation, not the complete User profile. */
public record ConversationContact(UUID id, String firstName, String lastName, String role,
        String gender, UUID tenantId, boolean active) {
    public String fullName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }
}
