package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ConversationContactResponse(UUID id, String firstName, String lastName, String roleCode,
        String role, String gender, UUID tenantId, Boolean active) { }
