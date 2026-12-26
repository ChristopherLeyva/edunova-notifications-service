package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationContact;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationFamilyLink;

import java.util.List;
import java.util.UUID;

public interface UserClientPort {
    Mono<List<UUID>> getStudentGuardians(UUID studentId);
    Mono<List<UUID>> getAllParents();
    Mono<UserProfile> getUser(UUID userId);
    /** Consulta interna para autorización; no degrada errores a un perfil vacío. */
    Mono<UserProfile> getUserForAuthorization(UUID userId);
    Mono<List<UUID>> getParentChildren(UUID parentId);

    /** Personal con rol de gestión (secretaría/coordinación/dirección) para avisos operativos. */
    Mono<List<UUID>> getManagementStaff();
    /**
     * Valida DNI + celular de un apoderado en vg-ms-user y devuelve su perfil.
     */
    Mono<UserProfile> verifyParent(String nationalId, String phone);
    Mono<ConversationContact> getConversationContact(UUID userId);
    Mono<List<ConversationContact>> getConversationDirectoryUsers();
    Mono<List<ConversationFamilyLink>> getConversationDirectoryLinks();
    Mono<List<ConversationFamilyLink>> getConversationChildren(UUID parentId);
}
