package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

public record InboxCountRestResponse(long total, long unread, long read) {
}
