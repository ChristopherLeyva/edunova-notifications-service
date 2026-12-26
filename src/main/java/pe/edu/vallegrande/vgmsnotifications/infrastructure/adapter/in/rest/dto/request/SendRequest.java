package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public class SendRequest {

    @com.fasterxml.jackson.annotation.JsonProperty("destinatarioId") @NotNull(message = "Seleccione un destinatario")
    @pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid(message = "Seleccione un destinatario válido")
    private UUID recipientId;

    @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true,
            description = "UUID del estudiante asociado al aviso. Puede omitirse en avisos generales.")
    @pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid(
            message = "Si se proporciona studentId, debe ser un UUID distinto de cero")
    private UUID studentId;

    @com.fasterxml.jackson.annotation.JsonProperty("tipo") @NotBlank(message = "tipo es obligatorio")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TYPE_LENGTH, message = "tipo no puede exceder " + pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TYPE_LENGTH + " caracteres")
    @Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.TYPE_IDENTIFIER_PATTERN, message = "tipo debe ser un identificador válido")
    private String notificationType;

    @com.fasterxml.jackson.annotation.JsonProperty("mensaje") @NotBlank(message = "mensaje es obligatorio")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_MESSAGE_LENGTH, message = "mensaje no puede exceder " + pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_MESSAGE_LENGTH + " caracteres")
    private String message;

    @com.fasterxml.jackson.annotation.JsonProperty("canal") @NotBlank(message = "canal es obligatorio")
    @Pattern(regexp = "^(web|externo|ambos)$", message = "canal debe ser web, externo o ambos")
    private String channel;

    @com.fasterxml.jackson.annotation.JsonProperty("prioridad") @Pattern(regexp = "^(normal|urgente|alta|media|baja)$", message = "prioridad debe ser normal, urgente, alta, media o baja")
    private String priority;

    @com.fasterxml.jackson.annotation.JsonProperty("titulo") @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TITLE_LENGTH, message = "titulo no puede exceder " + pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TITLE_LENGTH + " caracteres")
    private String title;

    @pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid(message = "Indique un remitente válido")
    private UUID senderUserId;

    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_IDEMPOTENCY_KEY_LENGTH, message = "La clave de envío no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_IDEMPOTENCY_KEY_LENGTH + " caracteres")
    private String idempotencyKey;

    public SendRequest() {}

    public UUID getRecipientId() { return recipientId; }
    public void setRecipientId(UUID recipientId) { this.recipientId = recipientId; }
    public UUID getStudentId() { return studentId; }
    public void setStudentId(UUID studentId) { this.studentId = studentId; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
