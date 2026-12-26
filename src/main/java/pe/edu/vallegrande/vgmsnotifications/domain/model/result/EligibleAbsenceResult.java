package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.time.LocalDate;
import java.util.UUID;

public record EligibleAbsenceResult(Long attendanceId, UUID studentId, String studentName,
        LocalDate date, LocalDate deadline) {}
