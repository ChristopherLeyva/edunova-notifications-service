package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class ConversationMessage {
    public static final int MAX_BODY_LENGTH = 10000;
    public static final int MAX_SENDER_NAME_LENGTH = 255;
    /** Nombre visible cuando el perfil del remitente no tiene nombre. */
    public static final String ANONYMOUS_SENDER = "Anónimo";
    /** Origen de un mensaje escrito directamente en el chat. */
    public static final String CHAT_SOURCE = "unknown";
    private UUID id;
    private UUID conversationId;
    private UUID senderUserId;
    private String senderName;
    private String body;
    private Boolean isRead;
    private LocalDateTime readAt;
    private UUID tenantId;
    private LocalDateTime createdAt;
    private LocalDateTime editedAt;
    private LocalDateTime deletedAt;
    private UUID deletedBy;
    private String updatedBy;
    private String source;

    private ConversationMessage() {}

    /**
     * Crea un mensaje nuevo: conversación, remitente y cuerpo son obligatorios y el
     * mensaje nace sin leer. La lectura la marca el repositorio por conversación.
     */
    public static ConversationMessage create(UUID conversationId, UUID senderUserId, String senderName,
            String body, UUID tenantId, String source, LocalDateTime createdAt) {
        if (conversationId == null || senderUserId == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el mensaje requiere conversación y remitente");
        }
        if (body == null || body.isBlank()) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el mensaje no puede estar vacío");
        }
        ConversationMessage message = new ConversationMessage();
        message.conversationId = conversationId;
        message.senderUserId = senderUserId;
        message.senderName = senderName;
        message.body = body;
        message.tenantId = tenantId;
        message.source = source;
        message.isRead = false;
        message.createdAt = createdAt;
        return message;
    }

    /** Reconstruye un mensaje persistido con su estado de lectura. */
    public static ConversationMessage restore(UUID id, UUID conversationId, UUID senderUserId,
            Boolean isRead, LocalDateTime readAt) {
        if (id == null || conversationId == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el mensaje persistido requiere id y conversación");
        }
        ConversationMessage message = new ConversationMessage();
        message.id = id;
        message.conversationId = conversationId;
        message.senderUserId = senderUserId;
        message.isRead = Boolean.TRUE.equals(isRead);
        message.readAt = readAt;
        return message;
    }

    /** Edita el cuerpo de un mensaje propio que no está en la papelera. */
    public void edit(String newBody, UUID editor, LocalDateTime at) {
        if (newBody == null || newBody.isBlank()) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el mensaje no puede estar vacío");
        }
        this.body = newBody.trim();
        this.editedAt = at;
        this.updatedBy = editor == null ? null : editor.toString();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getConversationId() { return conversationId; }
    public UUID getSenderUserId() { return senderUserId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public Boolean getIsRead() { return isRead; }
    public LocalDateTime getReadAt() { return readAt; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getEditedAt() { return editedAt; }
    public void setEditedAt(LocalDateTime value) { editedAt = value; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime value) { deletedAt = value; }
    public UUID getDeletedBy() { return deletedBy; }
    public void setDeletedBy(UUID value) { deletedBy = value; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String value) { updatedBy = value; }
    public String getSource() { return source; }
    public void setSource(String value) { source = value; }
}
