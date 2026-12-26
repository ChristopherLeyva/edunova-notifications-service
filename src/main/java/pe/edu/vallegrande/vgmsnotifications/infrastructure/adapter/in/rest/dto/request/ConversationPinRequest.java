package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotNull;

public class ConversationPinRequest {
    @NotNull(message = "pinned debe ser true o false")
    private Boolean pinned;

    public ConversationPinRequest() {}

    public Boolean getPinned() { return pinned; }
    public void setPinned(Boolean pinned) { this.pinned = pinned; }
}
