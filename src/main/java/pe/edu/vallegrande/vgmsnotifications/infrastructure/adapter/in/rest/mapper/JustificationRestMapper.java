package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.CreateJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.RejectJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EligibleAbsenceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.JustificationResponse;

public final class JustificationRestMapper {
    private JustificationRestMapper() {}

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.command.CreateJustificationCommand toDomain(CreateJustificationRequest value) {
        return new pe.edu.vallegrande.vgmsnotifications.domain.model.command.CreateJustificationCommand(
                value.getAttendanceId(), value.getNote(), value.getEvidenceUrl());
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.command.RejectJustificationCommand toDomain(RejectJustificationRequest value) {
        return new pe.edu.vallegrande.vgmsnotifications.domain.model.command.RejectJustificationCommand(value.getReason());
    }

    public static EligibleAbsenceResponse toResponse(pe.edu.vallegrande.vgmsnotifications.domain.model.result.EligibleAbsenceResult value) {
        return new EligibleAbsenceResponse(value.attendanceId(), value.studentId(), value.studentName(),
                value.date(), value.deadline());
    }

    public static JustificationResponse toResponse(pe.edu.vallegrande.vgmsnotifications.domain.model.result.JustificationResult value) {
        return new JustificationResponse(value.id(), value.attendanceId(), value.studentId(), value.studentName(),
                value.absenceDate(), value.note(), value.evidenceUrl(), value.status(), value.rejectionReason(),
                value.createdAt(), value.approvedAt());
    }
}
