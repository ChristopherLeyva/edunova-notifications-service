package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.util.UUID;

/** Resultado de entrega; no representa un estado HTTP. */
public class NotificationDeliveryResult {

    public NotificationDeliveryResult() {}

    private UUID notificationId;
    private String status;
    private String message;

    public NotificationDeliveryResult(UUID notificationId,String status,String message) {
        this.notificationId = notificationId;
        this.status = status;
        this.message = message;
    }

    public UUID getNotificationId() { return notificationId; }
    public void setNotificationId(UUID notificationId) { this.notificationId = notificationId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
