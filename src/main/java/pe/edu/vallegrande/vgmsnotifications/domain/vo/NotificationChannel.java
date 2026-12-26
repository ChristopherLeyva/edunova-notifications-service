package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.Arrays;

/** Canal de entrega de un aviso. */
public enum NotificationChannel {
    WEB("web"),
    EXTERNAL("externo"),
    BOTH("ambos");

    private final String code;

    NotificationChannel(String code) { this.code = code; }

    public String code() { return code; }

    public static boolean isKnown(String value) {
        return Arrays.stream(values()).anyMatch(channel -> channel.code.equals(value));
    }

    /** El canal externo y el combinado salen fuera de la bandeja web. */
    public static boolean reachesExternal(String value) {
        return EXTERNAL.code.equalsIgnoreCase(value) || BOTH.code.equalsIgnoreCase(value);
    }
}
