package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class MobileDeviceRequest {

    @NotBlank(message = "Indique el nombre del dispositivo")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_NAME_LENGTH, message = "El nombre del dispositivo no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice.MAX_NAME_LENGTH + " caracteres")
    private String deviceName;
    @NotNull(message = "Indique si el dispositivo es de confianza")
    private Boolean trusted;

    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public Boolean getTrusted() { return trusted; }
    public void setTrusted(Boolean trusted) { this.trusted = trusted; }
}
