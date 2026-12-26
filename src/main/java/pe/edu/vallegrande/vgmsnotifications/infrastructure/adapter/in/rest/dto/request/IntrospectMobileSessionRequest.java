package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Deliberately does not generate a token-bearing toString. */
public final class IntrospectMobileSessionRequest {
    public static final int MAX_TOKEN_LENGTH = 8192;
    @NotBlank @Size(max = MAX_TOKEN_LENGTH)
    @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private String token;
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
