package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.UUID;

/** Global account credential: ownership is userId; institution selection never grants access. */
public class MobileSession {

    private UUID id;

    private boolean isNew;

    private UUID userId;

    private UUID deviceId;

    private String refreshToken;

    private String ipAddress;

    private String userAgent;

    private boolean isActive;

    private LocalDateTime lastActivityAt;

    private LocalDateTime expiresAt;

    private LocalDateTime createdAt;

    private LocalDateTime closedAt;

    public MobileSession() {}

    public MobileSession(UUID userId, UUID deviceId, String refreshToken, LocalDateTime expiresAt, String ipAddress, String userAgent) {
        if (userId == null || deviceId == null || refreshToken == null || refreshToken.isBlank() || expiresAt == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "La sesión requiere usuario, dispositivo, token de renovación y vencimiento");
        }
        this.id = UUID.randomUUID();
        this.isNew = true;
        this.userId = userId;
        this.deviceId = deviceId;
        this.refreshToken = refreshToken;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.isActive = true;
        this.lastActivityAt = LocalDateTime.now(BUSINESS_ZONE);
        this.expiresAt = expiresAt;
        this.createdAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    public UUID getId() {
        return id;
    }

    public boolean isExpired() {
        return LocalDateTime.now(BUSINESS_ZONE).isAfter(expiresAt);
    }

    public void refresh() {
        this.lastActivityAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    /** Rota el token de renovación: el anterior deja de servir y el vencimiento se extiende. */
    public void rotate(String nextRefreshToken, LocalDateTime nextExpiresAt) {
        if (!isActive || nextRefreshToken == null || nextRefreshToken.isBlank() || nextExpiresAt == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "Solo una sesión activa puede renovarse con un token y vencimiento válidos");
        }
        refresh();
        this.refreshToken = nextRefreshToken;
        this.expiresAt = nextExpiresAt;
    }

    public void close() {
        this.isActive = false;
        this.closedAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    public void setId(UUID id) { this.id = id; }
    public boolean isNew() { return isNew; }
    public void setNew(boolean value) { this.isNew = value; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getDeviceId() { return deviceId; }
    public void setDeviceId(UUID deviceId) { this.deviceId = deviceId; }
    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public LocalDateTime getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(LocalDateTime lastActivityAt) { this.lastActivityAt = lastActivityAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }
}
