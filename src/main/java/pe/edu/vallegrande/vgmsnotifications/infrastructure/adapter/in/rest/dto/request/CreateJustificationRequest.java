package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CreateJustificationRequest {

    @NotNull(message = "Seleccione una asistencia")
    @jakarta.validation.constraints.Positive(message = "Seleccione una asistencia válida")
    private Long attendanceId;

    @com.fasterxml.jackson.annotation.JsonProperty("nota") @NotBlank(message = "La nota de justificación es obligatoria")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_NOTE_LENGTH, message = "La nota no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_NOTE_LENGTH + " caracteres")
    private String note;

    @com.fasterxml.jackson.annotation.JsonProperty("fotoUrl") @NotBlank(message = "La evidencia (foto o PDF) es obligatoria")
    @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_EVIDENCE_URL_LENGTH, message = "La URL de la evidencia no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.Justification.MAX_EVIDENCE_URL_LENGTH + " caracteres")
    private String evidenceUrl;

    public CreateJustificationRequest() {
    }

    public CreateJustificationRequest(Long attendanceId, String note, String evidenceUrl) {
        this.attendanceId = attendanceId;
        this.note = note;
        this.evidenceUrl = evidenceUrl;
    }

    public Long getAttendanceId() { return attendanceId; }
    public void setAttendanceId(Long attendanceId) { this.attendanceId = attendanceId; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getEvidenceUrl() { return evidenceUrl; }
    public void setEvidenceUrl(String evidenceUrl) { this.evidenceUrl = evidenceUrl; }
}
