package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import java.util.List;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ConversationCreateRequest {
    @NotBlank(message = "Indique el título de la conversación")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_TITLE_LENGTH)
    private String title;
    @NotBlank(message = "Indique el tipo de conversación")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_TYPE_LENGTH,
            message = "El tipo de conversación no puede superar "
                    + pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_TYPE_LENGTH + " caracteres")
    private String type;
    @NotNull(message = "Indique quién crea la conversación")
    @pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid
    private UUID createdBy;
    @NotEmpty(message = "Seleccione al menos un participante")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_PARTICIPANTS)
    private List<@NotNull @pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid UUID> participants;

    public ConversationCreateRequest() {}

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public List<UUID> getParticipants() { return participants; }
    public void setParticipants(List<UUID> participants) { this.participants = participants; }
}
