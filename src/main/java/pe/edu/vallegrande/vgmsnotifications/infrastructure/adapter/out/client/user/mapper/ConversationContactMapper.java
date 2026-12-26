package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationContact;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationFamilyLink;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FamilyLinkStatus;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.ConversationContactResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.ConversationFamilyLinkResponse;

public final class ConversationContactMapper {
    private ConversationContactMapper() { }
    public static ConversationContact toContact(ConversationContactResponse value) {
        String role = value.roleCode() != null ? value.roleCode() : value.role() != null ? value.role() : "USER";
        return new ConversationContact(value.id(), value.firstName(), value.lastName(),
                role.trim().toUpperCase(java.util.Locale.ROOT), value.gender(),
                value.tenantId(), Boolean.TRUE.equals(value.active()));
    }
    public static ConversationFamilyLink toLink(ConversationFamilyLinkResponse value) {
        return new ConversationFamilyLink(value.parentId(), value.studentId(), value.kinshipType(),
                Boolean.TRUE.equals(value.isPrimary()), FamilyLinkStatus.fromApi(value.status()));
    }
}
