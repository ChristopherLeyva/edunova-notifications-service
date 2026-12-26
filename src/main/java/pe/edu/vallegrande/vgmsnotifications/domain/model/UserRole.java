package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.Locale;
import java.util.Optional;

public enum UserRole {
    ADMIN, DIRECTOR, COORDINATOR, SECRETARY, DEVELOPER, TEACHER, AUXILIARY, PARENT, STUDENT, GATEWAY;

    public boolean matches(String value) {
        return value != null && name().equals(value.trim().toUpperCase(Locale.ROOT));
    }

    public static Optional<UserRole> parse(String value) {
        if (value == null) return Optional.empty();
        try { return Optional.of(valueOf(value.trim().toUpperCase(Locale.ROOT))); }
        catch (IllegalArgumentException ignored) { return Optional.empty(); }
    }
}
