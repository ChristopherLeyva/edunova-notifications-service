package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.HistoryResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.PagedResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.SendResponse;

public final class NotificationRestMapper {
    private NotificationRestMapper() {}

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand toDomain(SendRequest value) {
        var result = new pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand();
        result.setRecipientId(value.getRecipientId());
        result.setStudentId(value.getStudentId());
        result.setNotificationType(value.getNotificationType());
        result.setMessage(value.getMessage());
        result.setChannel(value.getChannel());
        result.setPriority(value.getPriority());
        result.setTitle(value.getTitle());
        result.setSenderUserId(value.getSenderUserId());
        result.setIdempotencyKey(value.getIdempotencyKey());
        return result;
    }

    public static SendResponse toResponse(pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult value) {
        return new SendResponse(value.getNotificationId(), value.getStatus(), value.getMessage());
    }

    public static HistoryResponse toResponse(pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationHistoryResult value) {
        var result = new HistoryResponse();
        result.setId(value.getId());
        result.setRecipientId(value.getRecipientId());
        result.setSenderUserId(value.getSenderUserId());
        result.setChannel(value.getChannel());
        result.setNotificationType(value.getNotificationType());
        result.setTitle(value.getTitle());
        result.setBody(value.getBody());
        result.setStatus(value.getStatus());
        result.setChannelStatus(value.getChannelStatus());
        result.setErrorMessage(value.getErrorMessage() == null ? null : "No se pudo completar la entrega");
        result.setSentAt(value.getSentAt());
        return result;
    }

    public static PagedResponse<HistoryResponse> toResponse(
            pe.edu.vallegrande.vgmsnotifications.domain.model.result.PageResult<pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationHistoryResult> value) {
        return new PagedResponse<>(value.getContent().stream().map(NotificationRestMapper::toResponse).toList(),
                value.getNumber(), value.getSize(), value.getTotalElements());
    }
}
