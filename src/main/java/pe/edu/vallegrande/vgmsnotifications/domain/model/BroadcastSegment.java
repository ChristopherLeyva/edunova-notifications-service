package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.Locale;

public enum BroadcastSegment {
    CUSTOM, ALL, GRADE, SECTION;
    public static BroadcastSegment parse(String value, BroadcastSegment fallback) {
        if (value == null) return fallback;
        try { return valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException("El tipo indicado no es válido"); }
    }
}
