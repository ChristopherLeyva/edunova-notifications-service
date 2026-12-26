package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RejectJustificationRequest {

    @com.fasterxml.jackson.annotation.JsonProperty("motivo") @NotBlank(message = "El motivo del rechazo es obligatorio")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_NOTE_LENGTH, message = "El motivo no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_NOTE_LENGTH + " caracteres")
    private String reason;

    public RejectJustificationRequest() {
    }

    public RejectJustificationRequest(String reason) {
        this.reason = reason;
    }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
