package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.Locale;

public enum NotificationResponseType {
    ACKNOWLEDGED, QUESTION;
    public static NotificationResponseType parse(String value, NotificationResponseType fallback) {
        if (value == null) return fallback;
        try { return valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException("El tipo indicado no es válido"); }
    }
    public String wireValue() { return name().toLowerCase(Locale.ROOT); }
}
