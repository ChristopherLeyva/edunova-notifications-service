package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public final class AuthenticatedUserId {

    private AuthenticatedUserId() {
    }

    public static UUID resolve(Object principal) {
        if (principal instanceof Jwt jwt) {
            return parse(jwt.getSubject());
        }
        if (principal instanceof String raw) {
            return parse(raw);
        }
        throw new AccessRequestException("Se requiere un usuario autenticado");
    }

    private static UUID parse(String value) {
        if (value == null || value.isBlank()) {
            throw new AccessRequestException("Token sin identidad de usuario");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new AccessRequestException("Identidad de usuario invalida");
        }
    }
}
