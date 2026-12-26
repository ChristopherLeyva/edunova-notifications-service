package pe.edu.vallegrande.vgmsnotifications.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_BROADCAST_RECIPIENTS;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_MESSAGE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_SEGMENT_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TITLE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TYPE_LENGTH;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority;
import java.util.List;
import java.util.UUID;

public class BroadcastSendRequest {

    @com.fasterxml.jackson.annotation.JsonProperty("destinatariosIds") @NotEmpty(message = "Seleccione al menos un destinatario")
    @Size(max = MAX_BROADCAST_RECIPIENTS, message = "No se pueden enviar más de " + MAX_BROADCAST_RECIPIENTS + " destinatarios por broadcast")
    private List<@NotNull UUID> recipientIds;

    @com.fasterxml.jackson.annotation.JsonProperty("tipo") @NotBlank(message = "tipo es obligatorio")
    @Size(max = MAX_TYPE_LENGTH, message = "tipo no puede exceder " + MAX_TYPE_LENGTH + " caracteres")
    private String notificationType;

    /** Título legible. Si no llega, la bandeja cae al tipo, igual que en el envío individual. */
    @com.fasterxml.jackson.annotation.JsonProperty("titulo") @Size(max = MAX_TITLE_LENGTH, message = "titulo no puede exceder " + MAX_TITLE_LENGTH + " caracteres")
    private String title;

    @com.fasterxml.jackson.annotation.JsonProperty("mensaje") @NotBlank(message = "mensaje es obligatorio")
    @Size(max = MAX_MESSAGE_LENGTH, message = "mensaje no puede exceder " + MAX_MESSAGE_LENGTH + " caracteres")
    private String message;

    @com.fasterxml.jackson.annotation.JsonProperty("prioridad") @Pattern(regexp = NotificationPriority.Codes.CANONICAL_PATTERN, message = "prioridad debe ser normal o urgente")
    private String priority;

    @NotNull(message = "Indique el remitente del aviso")
    private UUID senderUserId;

    @Size(max = MAX_SEGMENT_LENGTH, message = "El segmento no puede superar " + MAX_SEGMENT_LENGTH + " caracteres")
    private String segmentType;

    public BroadcastSendRequest() {}

    @com.fasterxml.jackson.annotation.JsonIgnore
    @jakarta.validation.constraints.AssertTrue(message = "Indique identificadores válidos para remitente y destinatarios")
    public boolean isIdentifiersValid() {
        UUID nil = new UUID(0, 0);
        return (senderUserId == null || !nil.equals(senderUserId))
                && (recipientIds == null || recipientIds.stream().noneMatch(nil::equals));
    }

    public List<UUID> getRecipientIds() { return recipientIds; }
    public void setRecipientIds(List<UUID> recipientIds) { this.recipientIds = recipientIds; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSegmentType() { return segmentType; }
    public void setSegmentType(String segmentType) { this.segmentType = segmentType; }
}
