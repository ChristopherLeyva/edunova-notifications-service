package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

public record MobileAuthTokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
