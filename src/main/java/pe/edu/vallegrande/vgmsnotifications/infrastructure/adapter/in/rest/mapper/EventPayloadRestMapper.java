package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.EventPayloadRequest;

public final class EventPayloadRestMapper {
    private EventPayloadRestMapper() {}
    public static EventPayload toDomain(EventPayloadRequest request) {
        return new EventPayload(request.studentId(), request.attendanceId(), request.date(), request.status(),
                request.grade(), request.courseId(), request.evaluationId(), request.academicYearId(),
                request.eventId(), request.tenantId(), request.tenantIdentifier(), request.institutionId());
    }
}
