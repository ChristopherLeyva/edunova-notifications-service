package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class MobileRefreshRequest {
    public static final int MAX_REFRESH_TOKEN_LENGTH = 500;

    @NotBlank(message = "El refresh token es obligatorio")
    @Size(max = MAX_REFRESH_TOKEN_LENGTH)
    private String refreshToken;

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
}
