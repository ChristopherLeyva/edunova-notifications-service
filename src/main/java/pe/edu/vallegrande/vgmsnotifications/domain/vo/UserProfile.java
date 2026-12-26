package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

/** Datos del usuario necesarios para autorización y notificaciones. */
public record UserProfile(UUID id, String firstName, String lastName, String tenantId, boolean active) {

    public java.util.Optional<UUID> institutionId() {
        if (tenantId == null || tenantId.isBlank()) return java.util.Optional.empty();
        try {
            UUID value = UUID.fromString(tenantId);
            return value.equals(new UUID(0, 0)) ? java.util.Optional.empty() : java.util.Optional.of(value);
        } catch (IllegalArgumentException ignored) { return java.util.Optional.empty(); }
    }

    public String displayName(String fallback) {
        String name = ((firstName == null ? "" : firstName) + " "
                + (lastName == null ? "" : lastName)).trim();
        return name.isBlank() ? fallback : name;
    }
}
