package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class CreateMobileAccessRequest {

    @NotBlank(message = "El número de teléfono es obligatorio")
    @Pattern(regexp = "^\\+?[1-9]\\d{6,14}$", message = "Formato de número inválido")
    private String phoneNumber;

    @com.fasterxml.jackson.annotation.JsonProperty("dni") @NotBlank(message = "El DNI es obligatorio")
    @Pattern(regexp = "^\\d{8}$", message = "El DNI debe tener 8 dígitos")
    private String nationalId;

    @NotBlank(message = "El nombre del dispositivo es obligatorio")
    @jakarta.validation.constraints.Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_NAME_LENGTH, message = "El nombre del dispositivo no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_NAME_LENGTH + " caracteres")
    private String deviceName;

    @NotBlank(message = "El ID del dispositivo es obligatorio")
    @jakarta.validation.constraints.Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_DEVICE_ID_LENGTH, message = "El identificador del dispositivo no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_DEVICE_ID_LENGTH + " caracteres")
    private String deviceId;

    @NotBlank(message = "La plataforma es obligatoria")
    @Pattern(regexp = "^(ios|android)$", message = "Plataforma debe ser ios o android")
    private String platform;

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getNationalId() { return nationalId; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
}
