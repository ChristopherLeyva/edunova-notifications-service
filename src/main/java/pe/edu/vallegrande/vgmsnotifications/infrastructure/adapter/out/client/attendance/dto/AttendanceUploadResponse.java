package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto;

public record AttendanceUploadResponse(Boolean success, String url, String message) {
}
