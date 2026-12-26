package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ConversationTitleRequest {
    @NotBlank(message = "El título es obligatorio")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_TITLE_LENGTH, message = "El título no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.MAX_TITLE_LENGTH + " caracteres")
    private String title;

    public String getTitle() { return title; }
    public void setTitle(String value) { title = value; }
}
