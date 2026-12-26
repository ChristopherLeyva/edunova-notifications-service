package pe.edu.vallegrande.vgmsnotifications.domain.model.command;

/** Datos de la solicitud de justificación, sin validadores de transporte. */
public class CreateJustificationCommand {

    public CreateJustificationCommand() {}

    private Long attendanceId;
    private String note;
    private String evidenceUrl;

    public CreateJustificationCommand(Long attendanceId,String note,String evidenceUrl) {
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
