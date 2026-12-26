package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

public record ConversationChild(UUID id, String fullName, String gender, String kinshipType,
        boolean primary, StudentAcademicContext academic) {
    public ConversationChild(UUID id, String fullName, String gender, String kinshipType, boolean primary) {
        this(id, fullName, gender, kinshipType, primary, null);
    }
}
