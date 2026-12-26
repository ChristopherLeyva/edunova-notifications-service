package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("mobile_devices")
public class MobileDeviceEntity implements Persistable<UUID> {

    @Id
    private UUID id;

    @Transient
    private boolean isNew;

    @Column("user_id")
    private UUID userId;

    @Column("device_name")
    private String deviceName;

    @Column("device_id")
    private String deviceId;

    private String platform;

    @Column("push_token")
    private String pushToken;

    @Column("ip_address")
    private String ipAddress;

    private boolean trusted;

    @Column("first_seen_at")
    private LocalDateTime firstSeenAt;

    @Column("last_seen_at")
    private LocalDateTime lastSeenAt;

    @Column("created_at")
    private LocalDateTime createdAt;

    public MobileDeviceEntity() {}

    public MobileDeviceEntity(UUID userId, String deviceName, String deviceId, String platform, String ipAddress) {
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

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }
    public void setNew(boolean value) { this.isNew = value; }

    public void setTrusted(boolean trusted) { this.trusted = trusted; }

    public void setId(UUID id) { this.id = id; }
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
