package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

final class ModelRules {
    private ModelRules() {}
    static UUID identifier(UUID value) {
        if (value == null || value.equals(new UUID(0, 0))) throw new BusinessException("Indique una identidad válida");
        return value;
    }
    static <T> T required(T value) {
        if (value == null) throw new BusinessException("Falta un dato obligatorio");
        return value;
    }
    static String text(String value, int maximumLength) {
        if (value == null || value.isBlank() || value.length() > maximumLength) throw new BusinessException("El texto no es válido");
        return value.trim();
    }
}
