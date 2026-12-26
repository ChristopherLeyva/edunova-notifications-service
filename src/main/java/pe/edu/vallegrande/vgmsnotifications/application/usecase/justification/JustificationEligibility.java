package pe.edu.vallegrande.vgmsnotifications.application.usecase.justification;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import reactor.core.publisher.Mono;

/** Qué falta puede justificarse: inasistencia reciente, no futura y de un hijo del apoderado. */
public class JustificationEligibility {

    /** Máximo de días naturales (después de la falta) para solicitar la justificación. */
    public static final int MAX_ELIGIBILITY_DAYS = 2;

    private final UserClientPort users;
    private final BusinessErrors failures;

    public JustificationEligibility(UserClientPort users, BusinessErrors failures) {
        this.users = users;
        this.failures = failures;
    }

    /** Fecha mínima de la falta que aún puede justificarse (hoy menos el plazo). */
    public LocalDate earliestEligibleDate() {
        return LocalDate.now(BUSINESS_ZONE).minusDays(MAX_ELIGIBILITY_DAYS);
    }

    public LocalDate deadlineFor(LocalDate absenceDate) {
        return absenceDate.plusDays(MAX_ELIGIBILITY_DAYS);
    }

    public Mono<Void> validate(AttendanceRecord att, UUID parentId) {
        return Mono.defer(() -> {
            requireJustifiableDate(att);
            UUID studentId = studentIdOf(att);
            return users.getParentChildren(parentId)
                    .defaultIfEmpty(List.of())
                    .flatMap(children -> children.contains(studentId)
                            ? Mono.<Void>empty()
                            : Mono.error(failures.forbidden("El estudiante no pertenece a este apoderado")));
        });
    }

    private void requireJustifiableDate(AttendanceRecord att) {
        if (att == null || !att.isAbsence()) {
            throw failures.invalid("Solo se pueden justificar registros de inasistencia");
        }
        if (att.date() == null) {
            throw failures.invalid("La asistencia no tiene fecha registrada");
        }
        if (att.date().isBefore(earliestEligibleDate())) {
            throw failures.invalid("Plazo vencido: la falta es del " + att.date()
                    + " y la justificación admite máximo " + MAX_ELIGIBILITY_DAYS + " días naturales después de la falta");
        }
        if (att.date().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw failures.invalid("La fecha de la falta no puede ser futura");
        }
    }

    public UUID studentIdOf(AttendanceRecord att) {
        return parseUuid(att.studentId()).orElseThrow(() -> failures.invalid("El estudiante no tiene una identidad válida"));
    }

    /** UUID no nulo ni vacío; el UUID cero tampoco identifica a nadie. */
    public static Optional<UUID> parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            UUID parsed = UUID.fromString(value.trim());
            return parsed.equals(new UUID(0, 0)) ? Optional.empty() : Optional.of(parsed);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
