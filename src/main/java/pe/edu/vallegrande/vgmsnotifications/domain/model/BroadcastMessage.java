package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class BroadcastMessage {
    public static final int MAX_SENDER_ROLE_LENGTH = 20;

    private UUID id;

    private UUID senderUserId;

    private String senderRole;

    private BroadcastSegment segmentType;

    private Integer gradeId;

    private Integer sectionId;

    private String notificationType;

    private Integer recipientCount;

    private String status;

    private UUID tenantId;

    private LocalDateTime sentAt;

    private String idempotencyKey;

    private BroadcastMessage() { }

    public static BroadcastMessage create(UUID senderId, String role, String segment, String type,
            int recipients, UUID tenant, LocalDateTime timestamp) {
        if (senderId == null || senderId.equals(new UUID(0, 0)) || tenant == null || tenant.equals(new UUID(0, 0))
                || role == null || role.isBlank() || segment == null || segment.isBlank()
                || type == null || !type.matches("[A-Za-z][A-Za-z0-9_-]{0,49}")
                || recipients < 0 || timestamp == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "Los datos del comunicado no son válidos");
        }
        var result = new BroadcastMessage();
        result.senderUserId = senderId;
        result.senderRole = role;
        result.segmentType = BroadcastSegment.parse(segment, BroadcastSegment.CUSTOM);
        result.notificationType = type;
        result.recipientCount = recipients;
        result.tenantId = tenant;
        result.sentAt = timestamp;
        result.status = DeliveryStatus.PENDING.name();
        return result;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }
    public String getSegmentType() { return segmentType.name(); }
    public void setSegmentType(String segmentType) { this.segmentType = BroadcastSegment.parse(segmentType, BroadcastSegment.CUSTOM); }
    public Integer getGradeId() { return gradeId; }
    public void setGradeId(Integer gradeId) { this.gradeId = gradeId; }
    public Integer getSectionId() { return sectionId; }
    public void setSectionId(Integer sectionId) { this.sectionId = sectionId; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public Integer getRecipientCount() { return recipientCount; }
    public void setRecipientCount(Integer recipientCount) { this.recipientCount = recipientCount; }
    public String getStatus() { return status; }

    /** Comunicado entregado: guarda la clave de reintento y la fecha de envío. */
    public void markSent(String deliveryKey, LocalDateTime at) {
        if (at == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "El envío del comunicado requiere fecha");
        }
        this.status = DeliveryStatus.SENT.name();
        this.idempotencyKey = deliveryKey;
        this.sentAt = at;
    }

    /** Intento que no quedó como envío vigente (fallido o repetido): libera la clave. */
    public void closeAttempt(DeliveryStatus outcome) {
        if (outcome != DeliveryStatus.FAILED && outcome != DeliveryStatus.REPLAYED) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "Un intento solo se cierra como fallido o repetido");
        }
        this.status = outcome.name();
        this.idempotencyKey = null;
    }

    /** Reconstruye el estado leído de la base de datos. */
    public void restoreDelivery(String status, LocalDateTime sentAt) {
        this.status = status;
        this.sentAt = sentAt;
    }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getSentAt() { return sentAt; }
}
