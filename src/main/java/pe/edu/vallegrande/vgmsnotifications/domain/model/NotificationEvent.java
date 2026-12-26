package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;

public class NotificationEvent {
    private UUID id;
    private String ingestionKey;
    private String eventType;
    private String sourceService;
    private String payload;
    private String status;
    private Integer retryCount;
    private Integer maxRetries;
    private LocalDateTime nextRetryAt;
    private LocalDateTime processedAt;
    private String errorMessage;
    private UUID tenantId;
    private LocalDateTime createdAt;

    public String getIngestionKey() { return ingestionKey; }
    public void setIngestionKey(String ingestionKey) { this.ingestionKey = ingestionKey; }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getSourceService() { return sourceService; }
    public void setSourceService(String sourceService) { this.sourceService = sourceService; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public String getStatus() { return status; }
    public Integer getRetryCount() { return retryCount; }
    public Integer getMaxRetries() { return maxRetries; }
    public LocalDateTime getNextRetryAt() { return nextRetryAt; }
    public LocalDateTime getProcessedAt() { return processedAt; }
    public String getErrorMessage() { return errorMessage; }

    /** Deja el evento pendiente, sin reintentos y listo para procesarse desde {@code now}. */
    public void enqueue(int maxRetries, LocalDateTime now) {
        if (maxRetries < 1 || now == null) throw new InvalidNotificationException("el evento requiere reintentos y fecha");
        this.status = DeliveryStatus.PENDING.name();
        this.retryCount = 0;
        this.maxRetries = maxRetries;
        this.nextRetryAt = now;
        this.createdAt = now;
    }

    /** Marca el evento procesado. Repetirlo no cambia la fecha original. */
    public void markProcessed(LocalDateTime now) {
        if (now == null) throw new InvalidNotificationException("el procesamiento requiere fecha");
        this.status = DeliveryStatus.PROCESSED.name();
        if (this.processedAt == null) this.processedAt = now;
    }

    /** Reconstruye el progreso leído de la base de datos. */
    public void restoreProgress(String status, Integer retryCount, Integer maxRetries,
                                LocalDateTime nextRetryAt, LocalDateTime processedAt, String errorMessage) {
        this.status = status;
        this.retryCount = retryCount;
        this.maxRetries = maxRetries;
        this.nextRetryAt = nextRetryAt;
        this.processedAt = processedAt;
        this.errorMessage = errorMessage;
    }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
