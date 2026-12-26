package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.Grade;

/** Contrato de los eventos entrantes: tipo admitido por origen y contenido coherente con él. */
public final class NotificationEventPayload {
    private static final String ATTENDANCE = "attendance";
    private static final String GRADING = "grading";
    private static final Map<String, Set<String>> EVENT_TYPES = Map.of(
            ATTENDANCE, Set.of("ABSENCE", "TARDINESS", "ATTENDANCE_RECORDED"),
            GRADING, Set.of("GRADE_PUBLISHED", "GRADES_PUBLISHED"),
            "evaluation", Set.of("EVALUATION_PUBLISHED"));
    private static final UUID NIL = new UUID(0, 0);

    private NotificationEventPayload() { }

    public static void validate(String eventType, String source, EventPayload payload) {
        if (!EVENT_TYPES.getOrDefault(source, Set.of()).contains(eventType)
                || payload == null || payload.studentId() == null) throw invalid();
        if (payload.identifiers().contains(NIL)) throw invalid();
        if (payload.references().stream().anyMatch(value -> value <= 0)) throw invalid();
        if (payload.status() != null && (!ATTENDANCE.equals(source) || !AttendanceStatus.isCode(payload.status()))) throw invalid();
        if (payload.grade() != null && (!GRADING.equals(source) || !Grade.isValid(payload.grade()))) throw invalid();
    }

    private static BusinessException invalid() {
        return new BusinessException(FailureReason.INVALID_INPUT, "El contenido no cumple el contrato del evento");
    }
}
