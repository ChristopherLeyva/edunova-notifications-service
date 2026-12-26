package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.Locale;

/**
 * Estado de un vínculo apoderado–estudiante tal como lo publica vg-ms-user.
 * Solo {@link #CREATED} habilita conversaciones; un valor vacío o desconocido
 * queda en {@link #UNKNOWN} y nunca se considera aprobado.
 */
public enum FamilyLinkStatus {
    PENDING, CREATED, REJECTED, UNKNOWN;

    /** Convierte el estado recibido del servicio de usuarios sin fallar ante valores nuevos. */
    public static FamilyLinkStatus fromApi(String value) {
        if (value == null || value.isBlank()) return UNKNOWN;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknownStatus) {
            return UNKNOWN;
        }
    }
}
