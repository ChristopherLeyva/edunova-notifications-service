package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto;

/** Contrato de vg-ms-user; un directorio, apoderado o relación puede traer solo parte de los campos. */
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public record UserResponse(String id, String userId, String parentId, String studentId,
                           String firstName, String lastName, String tenantId,
                           Boolean active, String roleCode, String role) {
}
