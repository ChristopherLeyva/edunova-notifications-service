package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

public class MobileAccessStatusResponse {

    private String status;

    public MobileAccessStatusResponse() {}

    public MobileAccessStatusResponse(String status) {
        this.status = status;
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
