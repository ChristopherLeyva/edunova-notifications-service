package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.UUID;

public class MobileAccess {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_EXPIRED = "EXPIRED";
    /** Respuesta única ante cualquier solicitud que no permite ingresar: no revela el motivo. */
    public static final String UNAVAILABLE_MESSAGE = "La solicitud no está disponible para ingresar";
    /** Minutos que tiene el apoderado para ingresar tras la aprobación. */
    public static final int APPROVED_ENTRY_MINUTES = 5;

    private UUID id;

    private boolean isNew;

    private UUID userId;

    private String nationalId;

    private String phoneNumber;

    private String firstName;

    private String lastName;

    private String status;

    private String deviceId;

    private String deviceName;

    private String platform;

    private LocalDateTime createdAt;

    private LocalDateTime expiresAt;

    private LocalDateTime decidedAt;

    private UUID decidedBy;

    private UUID institutionId;

    public MobileAccess() {}

    public MobileAccess(UUID userId, String nationalId, String phoneNumber, String firstName, String lastName,
                               String deviceId, String deviceName, String platform, LocalDateTime expiresAt) {
        if (userId == null || MobileDevice.invalidText(nationalId, MobileDevice.MAX_NAME_LENGTH)
                || MobileDevice.invalidText(phoneNumber, MobileDevice.MAX_NAME_LENGTH)
                || MobileDevice.invalidText(deviceId, MobileDevice.MAX_DEVICE_ID_LENGTH)
                || MobileDevice.invalidText(deviceName, MobileDevice.MAX_NAME_LENGTH)
                || MobileDevice.invalidText(platform, MobileDevice.MAX_NAME_LENGTH) || expiresAt == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "La solicitud requiere apoderado, DNI, celular, dispositivo, plataforma y vencimiento");
        }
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

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) { this.id = id; }
    public boolean isNew() { return isNew; }
    public void setNew(boolean value) { this.isNew = value; }

    public boolean isExpired() {
        return LocalDateTime.now(BUSINESS_ZONE).isAfter(expiresAt);
    }

    public void markExpired() {
        this.status = STATUS_EXPIRED;
        this.decidedAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    public void approve(UUID adminUserId) {
        this.status = STATUS_APPROVED;
        this.decidedAt = LocalDateTime.now(BUSINESS_ZONE);
        this.decidedBy = adminUserId;
        this.expiresAt = LocalDateTime.now(BUSINESS_ZONE).plusMinutes(APPROVED_ENTRY_MINUTES);
    }

    public void reject(UUID adminUserId) {
        this.status = STATUS_REJECTED;
        this.decidedAt = LocalDateTime.now(BUSINESS_ZONE);
        this.decidedBy = adminUserId;
    }

    // Issued only in the creation response; persistence deliberately has no proof column.
    private String requestProof;
    public String getRequestProof() { return requestProof; }
    public void setRequestProof(String value) { requestProof = value; }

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
