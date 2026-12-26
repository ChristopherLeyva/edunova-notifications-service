package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.Arrays;
import java.util.Optional;

/** Estados de asistencia con el código de una letra que publica vg-ms-attendance. */
public enum AttendanceStatus {
    PRESENT("P"),
    ABSENT("F"),
    LATE("T"),
    EXCUSED("J");

    private final String code;

    AttendanceStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /** Traduce el código remoto; un código desconocido o nulo no es un estado válido. */
    public static Optional<AttendanceStatus> fromCode(String code) {
        return code == null ? Optional.empty()
                : Arrays.stream(values()).filter(status -> status.code.equals(code.trim())).findFirst();
    }

    public static boolean isCode(String code) {
        return fromCode(code).isPresent();
    }
}
