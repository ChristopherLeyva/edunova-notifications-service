package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

public record AttendanceSummaryResponse(
        @com.fasterxml.jackson.annotation.JsonProperty("estudianteId") @com.fasterxml.jackson.annotation.JsonAlias("studentId") UUID studentId,
        @com.fasterxml.jackson.annotation.JsonProperty("estudianteNombre") String studentName, LocalDate startDate,
        LocalDate endDate, int total, int present, int absent, int late, int lateJustified,
        int justified, java.math.BigDecimal attendanceRate) { }
