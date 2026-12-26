package pe.edu.vallegrande.vgmsnotifications.domain.model.command;

public class RejectJustificationCommand {

    public RejectJustificationCommand() {}

    private String reason;

    public RejectJustificationCommand(String reason) {
        this.reason = reason;
    }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
