package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.EligibleAbsenceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.JustificationResult;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.CreateJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.RejectJustificationRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JustificationRestMapperTest {

    @Test
    void requestMappingPreservesEvidenceAndRejectionReason() {
        var create = JustificationRestMapper.toDomain(new CreateJustificationRequest(77L, "Medical note", "proof.pdf"));
        assertThat(create.getAttendanceId()).isEqualTo(77L);
        assertThat(create.getNote()).isEqualTo("Medical note");
        assertThat(create.getEvidenceUrl()).isEqualTo("proof.pdf");
        assertThat(JustificationRestMapper.toDomain(new RejectJustificationRequest("Unreadable"))
                .getReason()).isEqualTo("Unreadable");
    }

    @Test
    void responseMappingPreservesDeadlineAndDecisionAuditFields() {
        UUID student = UUID.randomUUID();
        LocalDate absenceDate = LocalDate.of(2026, 10, 20);
        LocalDateTime created = absenceDate.atStartOfDay();
        LocalDateTime approved = created.plusDays(1);

        var eligible = JustificationRestMapper.toResponse(
                new EligibleAbsenceResult(77L, student, "Student", absenceDate, absenceDate.plusDays(2)));
        assertThat(eligible.studentId()).isEqualTo(student);
        assertThat(eligible.deadline()).isEqualTo(absenceDate.plusDays(2));

        var justification = JustificationRestMapper.toResponse(
                new JustificationResult(UUID.randomUUID(), 77L, student, "Student", absenceDate,
                        "Proof", "proof.pdf", "APPROVED", null, created, approved));
        assertThat(justification.status()).isEqualTo("APPROVED");
        assertThat(justification.evidenceUrl()).isEqualTo("proof.pdf");
        assertThat(justification.approvedAt()).isEqualTo(approved);
    }
}
