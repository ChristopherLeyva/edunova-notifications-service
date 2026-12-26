package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.time.LocalDate;
import java.util.UUID;

/** Conteos por registro de clase, calculados por Attendance dentro de la institución. */
public record StudentAttendanceResult(UUID studentId, String studentName, LocalDate startDate,
        LocalDate endDate, int total, int present, int absent, int late, int lateJustified,
        int justified, java.math.BigDecimal attendanceRate) { }
