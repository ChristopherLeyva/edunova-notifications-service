package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("mobile_access_requests")
public class MobileAccessRequestEntity implements Persistable<UUID> {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    @Id
    private UUID id;

    @Transient
    private boolean isNew;

    @Column("user_id")
    private UUID userId;

    @Column("dni")
    private String nationalId;

    @Column("phone_number")
    private String phoneNumber;

    @Column("first_name")
    private String firstName;

    @Column("last_name")
    private String lastName;

    private String status;

    @Column("device_id")
    private String deviceId;

    @Column("device_name")
    private String deviceName;

    private String platform;

    @Column("created_at")
    private LocalDateTime createdAt;

    @Column("expires_at")
    private LocalDateTime expiresAt;

    @Column("decided_at")
    private LocalDateTime decidedAt;

    @Column("decided_by")
    private UUID decidedBy;

    @Column("institution_id")
    private UUID institutionId;

    public MobileAccessRequestEntity() {}

    public MobileAccessRequestEntity(UUID userId, String nationalId, String phoneNumber, String firstName, String lastName,
                               String deviceId, String deviceName, String platform, LocalDateTime expiresAt) {
        this.id = UUID.randomUUID();
        this.isNew = true;
        this.userId = userId;
        this.nationalId = nationalId;
        this.phoneNumber = phoneNumber;
        this.firstName = firstName;
        this.lastName = lastName;
        this.status = STATUS_PENDING;
        this.deviceId = deviceId;
        this.deviceName = deviceName;
        this.platform = platform;
        this.createdAt = LocalDateTime.now(BUSINESS_ZONE);
        this.expiresAt = expiresAt;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public void setId(UUID id) { this.id = id; }
    public void setNew(boolean value) { this.isNew = value; }

    public boolean isExpired() {
        return LocalDateTime.now(BUSINESS_ZONE).isAfter(expiresAt);
    }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getNationalId() { return nationalId; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public void setDecidedAt(LocalDateTime decidedAt) { this.decidedAt = decidedAt; }
    public UUID getDecidedBy() { return decidedBy; }
    public void setDecidedBy(UUID decidedBy) { this.decidedBy = decidedBy; }
    public UUID getInstitutionId() { return institutionId; }
    public void setInstitutionId(UUID institutionId) { this.institutionId = institutionId; }
}
