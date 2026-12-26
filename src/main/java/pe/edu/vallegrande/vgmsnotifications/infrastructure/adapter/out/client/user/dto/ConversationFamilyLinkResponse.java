package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ConversationFamilyLinkResponse(UUID parentId, UUID studentId, String kinshipType,
        Boolean isPrimary, String status) { }
