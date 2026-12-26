package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record StudentAttendanceResponse(UUID studentId, String studentName,
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate startDate,
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate endDate,
        int total, int present, int absent, int late, int lateJustified,
        int justified, java.math.BigDecimal attendanceRate) { }
