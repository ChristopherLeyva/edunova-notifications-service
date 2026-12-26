package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.UUID;

public final class UuidValidator implements ConstraintValidator<ValidUuid, UUID> {
    @Override
    public boolean isValid(UUID value, ConstraintValidatorContext context) {
        return value == null || value.getMostSignificantBits() != 0 || value.getLeastSignificantBits() != 0;
    }
}
