package pe.edu.vallegrande.vgmsnotifications.domain.model.command;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_IDEMPOTENCY_KEY_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_MESSAGE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TITLE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TYPE_LENGTH;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationChannel;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority;

import java.util.UUID;

/** Solicitud de envío del núcleo; independiente del contrato HTTP. */
public class SendNotificationCommand {

    public SendNotificationCommand() {}

    private UUID recipientId;
    private UUID studentId;
    private String notificationType;
    private String message;
    private String channel;
    private String priority;
    private String title;
    private UUID senderUserId;
    private String idempotencyKey;

    public void validate() {
        if (!validId(recipientId) || (studentId != null && !validId(studentId))
                || (senderUserId != null && !validId(senderUserId))) invalid("Indique identificadores válidos");
        if (notificationType == null || notificationType.isBlank() || notificationType.length() > MAX_TYPE_LENGTH)
            invalid("Indique un tipo de notificación de hasta " + MAX_TYPE_LENGTH + " caracteres");
        if (message == null || message.isBlank() || message.length() > MAX_MESSAGE_LENGTH)
            invalid("Indique un mensaje de hasta " + MAX_MESSAGE_LENGTH + " caracteres");
        if (title != null && title.length() > MAX_TITLE_LENGTH)
            invalid("El título no puede superar " + MAX_TITLE_LENGTH + " caracteres");
        if (channel != null && !NotificationChannel.isKnown(channel)) invalid("El canal de envío no es válido");
        if (priority != null && NotificationPriority.parse(priority).isEmpty()) invalid("La prioridad no es válida");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH))
            invalid("La clave de envío debe tener entre 1 y " + MAX_IDEMPOTENCY_KEY_LENGTH + " caracteres");
    }

    private static boolean validId(UUID id) { return id != null && !id.equals(new UUID(0, 0)); }

    private static void invalid(String message) {
        throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(message);
    }

    public SendNotificationCommand(UUID recipientId,UUID studentId,String notificationType,String message,String channel,String priority,String title,UUID senderUserId,String idempotencyKey) {
        this.recipientId = recipientId;
        this.studentId = studentId;
        this.notificationType = notificationType;
        this.message = message;
        this.channel = channel;
        this.priority = priority;
        this.title = title;
        this.senderUserId = senderUserId;
        this.idempotencyKey = idempotencyKey;
    }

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
