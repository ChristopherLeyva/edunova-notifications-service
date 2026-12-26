package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Prioridad de un aviso. Los alias heredados (alta, media, baja) se traducen a las dos canónicas. */
public enum NotificationPriority {
    NORMAL(Codes.NORMAL, "media", "baja"),
    URGENT(Codes.URGENT, "alta");

    /** Códigos canónicos como constantes, para usarlos también en anotaciones de validación. */
    public static final class Codes {
        public static final String NORMAL = "normal";
        public static final String URGENT = "urgente";
        public static final String CANONICAL_PATTERN = "^(" + NORMAL + "|" + URGENT + ")$";
        private Codes() { }
    }

    private final String code;
    private final String[] aliases;

    NotificationPriority(String code, String... aliases) {
        this.code = code;
        this.aliases = aliases;
    }

    public String code() { return code; }

    /** Acepta el código canónico o un alias heredado. */
    public static Optional<NotificationPriority> parse(String value) {
        if (value == null) return Optional.empty();
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(priority -> priority.code.equals(normalized) || Arrays.asList(priority.aliases).contains(normalized))
                .findFirst();
    }

    /** Solo el código canónico (normal o urgente). */
    public static boolean isCanonical(String value) {
        return Arrays.stream(values()).anyMatch(priority -> priority.code.equals(value));
    }

    /** Código canónico; una prioridad ausente o desconocida se trata como normal. */
    public static String normalize(String value) {
        return parse(value).orElse(NORMAL).code;
    }
}
