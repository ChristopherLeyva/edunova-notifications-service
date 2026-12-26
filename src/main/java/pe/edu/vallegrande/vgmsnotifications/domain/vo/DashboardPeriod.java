package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.time.LocalDate;
import java.util.Arrays;

/** Ventana de tiempo del tablero, expresada en días hacia atrás desde hoy. */
public enum DashboardPeriod {
    TODAY("today", 0),
    WEEK("week", 7),
    MONTH("month", 30),
    QUARTER("quarter", 90);

    private final String code;
    private final int days;

    DashboardPeriod(String code, int days) {
        this.code = code;
        this.days = days;
    }

    public String code() { return code; }

    public LocalDate startFrom(LocalDate end) { return end.minusDays(days); }

    /** Un período ausente o desconocido usa la semana. */
    public static DashboardPeriod parse(String value) {
        return Arrays.stream(values()).filter(period -> period.code.equals(value)).findFirst().orElse(WEEK);
    }
}
