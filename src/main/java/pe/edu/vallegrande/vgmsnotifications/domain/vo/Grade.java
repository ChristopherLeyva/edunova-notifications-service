package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.math.BigDecimal;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

/** Calificación vigesimal: la única fuente del rango 0..20 para la API y el dominio. */
public record Grade(BigDecimal value) {
    public static final String MIN = "0";
    public static final String MAX = "20";
    private static final BigDecimal LOWER = new BigDecimal(MIN);
    private static final BigDecimal UPPER = new BigDecimal(MAX);

    public Grade {
        if (!isValid(value)) {
            throw new BusinessException("La nota debe estar entre " + MIN + " y " + MAX);
        }
    }

    public static boolean isValid(BigDecimal value) {
        return value != null && value.compareTo(LOWER) >= 0 && value.compareTo(UPPER) <= 0;
    }
}
