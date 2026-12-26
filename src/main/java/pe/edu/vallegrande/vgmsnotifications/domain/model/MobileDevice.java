package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.UUID;

/** Global account credential: ownership is userId; institution selection never grants access. */
public class MobileDevice {
    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_DEVICE_ID_LENGTH = 255;

    private UUID id;

    private boolean isNew;

    private UUID userId;

    private String deviceName;

    private String deviceId;

    private String platform;

    private String pushToken;

    private String ipAddress;

    private boolean trusted;

    private LocalDateTime firstSeenAt;

    private LocalDateTime lastSeenAt;

    private LocalDateTime createdAt;

    public MobileDevice() {}

    public MobileDevice(UUID userId, String deviceName, String deviceId, String platform, String ipAddress) {
        if (userId == null || invalidText(deviceName, MAX_NAME_LENGTH) || invalidText(deviceId, MAX_DEVICE_ID_LENGTH)) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "El dispositivo requiere dueño, nombre e identificador válidos");
        }
        this.id = UUID.randomUUID();
        this.isNew = true;
        this.userId = userId;
        this.deviceName = deviceName;
        this.deviceId = deviceId;
        this.platform = platform;
        this.ipAddress = ipAddress;
        this.trusted = false;
        this.firstSeenAt = LocalDateTime.now(BUSINESS_ZONE);
        this.lastSeenAt = LocalDateTime.now(BUSINESS_ZONE);
        this.createdAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    /** Texto obligatorio: no nulo, no vacío y dentro del máximo permitido. */
    static boolean invalidText(String value, int maxLength) {
        return value == null || value.isBlank() || value.length() > maxLength;
    }

    public UUID getId() {
        return id;
    }

    public void markSeen(String ipAddress) {
        this.lastSeenAt = LocalDateTime.now(BUSINESS_ZONE);
        if (ipAddress != null) this.ipAddress = ipAddress;
    }

    public void setTrusted(boolean trusted) { this.trusted = trusted; }

    public void setId(UUID id) { this.id = id; }
    public boolean isNew() { return isNew; }
    public void setNew(boolean value) { this.isNew = value; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getPushToken() { return pushToken; }
    public void setPushToken(String pushToken) { this.pushToken = pushToken; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public boolean isTrusted() { return trusted; }
    public LocalDateTime getFirstSeenAt() { return firstSeenAt; }
    public void setFirstSeenAt(LocalDateTime firstSeenAt) { this.firstSeenAt = firstSeenAt; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
