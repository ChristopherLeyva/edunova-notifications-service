package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

public record ConversationFamilyLink(UUID parentId, UUID studentId, String kinshipType,
        boolean primary, FamilyLinkStatus status) {
    public boolean approved() { return status == FamilyLinkStatus.CREATED; }
}
