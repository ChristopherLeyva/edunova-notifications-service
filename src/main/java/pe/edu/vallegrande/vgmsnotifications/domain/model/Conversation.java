package pe.edu.vallegrande.vgmsnotifications.domain.model;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class Conversation {
    public static final int MAX_TITLE_LENGTH = 255;
    /** Caracteres del último mensaje que se guardan como vista previa. */
    public static final int MAX_PREVIEW_LENGTH = 255;
    public static final int MAX_TYPE_LENGTH = 20;
    public static final int MAX_PARTICIPANTS = 100;
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = NotificationLimits.MAX_IDEMPOTENCY_KEY_LENGTH;
    /** Clave de idempotencia de creación: caracteres seguros y longitud acotada. */
    public static final String IDEMPOTENCY_KEY_PATTERN = NotificationLimits.IDEMPOTENCY_KEY_PATTERN;
    public static final String DEFAULT_TYPE = "direct";

    private UUID id;
    private String title;
    private String type;
    private UUID createdBy;
    private List<UUID> participants;
    private LocalDateTime lastMessageAt;
    private String lastMessagePreview;
    private Integer messageCount;
    private Boolean isActive;
    private Boolean isPinned;
    private UUID tenantId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;
    private UUID deletedBy;
    private String updatedBy;

    private Conversation(String title, String type, UUID creator, List<UUID> participants, UUID tenantId, LocalDateTime createdAt) {
        if (title == null || title.isBlank() || title.length() > MAX_TITLE_LENGTH || type == null || type.isBlank()
                || type.length() > MAX_TYPE_LENGTH || creator == null || tenantId == null || createdAt == null
                || participants == null || participants.size() > MAX_PARTICIPANTS || participants.stream().anyMatch(java.util.Objects::isNull)) {
            throw new BusinessException("Los datos de la conversación no son válidos");
        }
        this.title = title.trim(); this.type = ModelRules.text(type, MAX_TYPE_LENGTH); this.createdBy = ModelRules.identifier(creator);
        this.participants = List.copyOf(participants); this.tenantId = ModelRules.identifier(tenantId);
        this.createdAt = ModelRules.required(createdAt); this.updatedAt = createdAt;
        this.messageCount = 0; this.isActive = true; this.isPinned = false;
    }

    public static Conversation restore(String title, String type, UUID creator, List<UUID> participants,
            UUID tenantId, LocalDateTime createdAt) {
        return new Conversation(title, type, creator, participants, tenantId, createdAt);
    }

    public static Conversation create(String title, String type, UUID creator, List<UUID> participants,
            UUID tenantId, LocalDateTime now) {
        Conversation value = new Conversation(title, type, creator, participants, tenantId, now);
        if (participants.isEmpty() || !participants.contains(creator)) {
            throw new BusinessException("El creador debe participar en la conversación");
        }
        return value;
    }

    public void pin(boolean pinned, LocalDateTime now) {
        if (Boolean.FALSE.equals(isActive) || deletedAt != null) {
            throw new BusinessException("La conversación no está activa");
        }
        isPinned = pinned;
        updatedAt = java.util.Objects.requireNonNull(now);
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = ModelRules.identifier(id); }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = ModelRules.text(title, MAX_TITLE_LENGTH); }
    public String getType() { return type; }
    public void setType(String type) { this.type = ModelRules.text(type, MAX_TYPE_LENGTH); }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = ModelRules.identifier(createdBy); }
    public List<UUID> getParticipants() { return participants; }
    public void setParticipants(List<UUID> participants) {
        if (participants == null || participants.size() > MAX_PARTICIPANTS || participants.stream().anyMatch(java.util.Objects::isNull)) {
            throw new BusinessException("Los participantes no son válidos");
        }
        this.participants = List.copyOf(participants);
    }
    public LocalDateTime getLastMessageAt() { return lastMessageAt; }
    public void setLastMessageAt(LocalDateTime lastMessageAt) { this.lastMessageAt = lastMessageAt; }
    public String getLastMessagePreview() { return lastMessagePreview; }
    public void setLastMessagePreview(String lastMessagePreview) { this.lastMessagePreview = lastMessagePreview; }
    public Integer getMessageCount() { return messageCount; }
    public void setMessageCount(Integer messageCount) {
        if (messageCount == null || messageCount < 0) throw new BusinessException("El conteo de mensajes no es válido");
        this.messageCount = messageCount;
    }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = ModelRules.required(isActive); }
    public Boolean getIsPinned() { return isPinned; }
    public void setIsPinned(Boolean isPinned) { this.isPinned = ModelRules.required(isPinned); }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = ModelRules.identifier(tenantId); }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = ModelRules.required(createdAt); }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = ModelRules.required(updatedAt); }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime value) { deletedAt = value; }
    public UUID getDeletedBy() { return deletedBy; }
    public void setDeletedBy(UUID value) { deletedBy = value; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String value) { updatedBy = value; }
}
