package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** UUID syntax is decoded by Jackson; this constraint rejects the nil identifier. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UuidValidator.class)
public @interface ValidUuid {
    String message() default "Indique un identificador válido";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
