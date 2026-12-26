package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;

public class ConversationMessageRequest {
    @NotNull(message = "Indique quién envía el mensaje")
    @ValidUuid
    private UUID senderUserId;
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_SENDER_NAME_LENGTH, message = "El nombre del remitente no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_SENDER_NAME_LENGTH + " caracteres")
    private String senderName;
    @NotBlank(message = "Escriba el mensaje")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_BODY_LENGTH, message = "El mensaje no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.MAX_BODY_LENGTH + " caracteres")
    private String body;

    public ConversationMessageRequest() {}

    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
}
