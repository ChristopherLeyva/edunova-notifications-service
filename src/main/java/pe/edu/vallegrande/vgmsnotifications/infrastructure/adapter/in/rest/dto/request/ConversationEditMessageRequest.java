package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ConversationEditMessageRequest {
    @NotBlank(message = "El mensaje es obligatorio")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_BODY_LENGTH, message = "El mensaje no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_BODY_LENGTH + " caracteres")
    private String body;

    public String getBody() { return body; }
    public void setBody(String value) { body = value; }
}
