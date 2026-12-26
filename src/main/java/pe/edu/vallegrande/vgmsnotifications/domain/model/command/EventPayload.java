package pe.edu.vallegrande.vgmsnotifications.domain.model.command;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Datos tipados de un evento entrante de asistencia, notas o evaluaciones. */
public record EventPayload(UUID studentId, Long attendanceId, LocalDate date, String status, BigDecimal grade,
                           Long courseId, Long evaluationId, Long academicYearId, UUID eventId,
                           UUID tenantId, UUID tenantIdentifier, UUID institutionId) {

    /** Evento mínimo: solo el estudiante afectado. */
    public static EventPayload forStudent(UUID studentId) {
        return new EventPayload(studentId, null, null, null, null, null, null, null, null, null, null, null);
    }

    /** Sedes que el emisor declara dentro del contenido (pueden venir en tres campos). */
    public List<UUID> declaredTenants() {
        return Stream.of(tenantId, tenantIdentifier, institutionId).filter(Objects::nonNull).toList();
    }

    public List<UUID> identifiers() {
        return Stream.of(studentId, eventId, tenantId, tenantIdentifier, institutionId).filter(Objects::nonNull).toList();
    }

    public List<Long> references() {
        return Stream.of(attendanceId, courseId, evaluationId, academicYearId).filter(Objects::nonNull).toList();
    }

    /** Forma persistida: solo los campos presentes, con los nombres del contrato del evento. */
    public Map<String, Object> toFields() {
        Map<String, Object> fields = new LinkedHashMap<>();
        put(fields, "studentId", studentId);
        put(fields, "attendanceId", attendanceId);
        put(fields, "date", date);
        put(fields, "status", status);
        put(fields, "grade", grade);
        put(fields, "courseId", courseId);
        put(fields, "evaluationId", evaluationId);
        put(fields, "academicYearId", academicYearId);
        put(fields, "eventId", eventId);
        put(fields, "tenantId", tenantId);
        put(fields, "tenant_id", tenantIdentifier);
        put(fields, "institutionId", institutionId);
        return fields;
    }

    private static void put(Map<String, Object> fields, String name, Object value) {
        if (value != null) fields.put(name, value instanceof UUID || value instanceof LocalDate ? value.toString() : value);
    }
}
