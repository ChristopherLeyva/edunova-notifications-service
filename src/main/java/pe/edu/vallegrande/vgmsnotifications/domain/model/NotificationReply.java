package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class NotificationReply {
    /** Longitud máxima de la respuesta corta del apoderado (API, caso de uso y base de datos). */
    public static final int MAX_RESPONSE_TEXT_LENGTH = 20;

    private UUID id;
    private UUID notificationId;
    private UUID responderUserId;
    private String responseType;
    private String responseText;
    private UUID tenantId;
    private LocalDateTime createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getNotificationId() { return notificationId; }
    public void setNotificationId(UUID notificationId) { this.notificationId = notificationId; }
    public UUID getResponderUserId() { return responderUserId; }
    public void setResponderUserId(UUID responderUserId) { this.responderUserId = responderUserId; }
    public String getResponseType() { return responseType; }
    public void setResponseType(String responseType) { this.responseType = responseType; }
    public String getResponseText() { return responseText; }
    public void setResponseText(String responseText) { this.responseText = responseText; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
