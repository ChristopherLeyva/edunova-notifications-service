package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationEventUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.IngestNotificationEventRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.IngestNotificationEventResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.NotificationEventResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.NotificationEventRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/notifications/events")
public class NotificationEventRest {

    private final ProcessNotificationEventUseCase eventUseCase;
    private final NotificationEventRestMapper mapper;
    private final NotificationsAccessPolicy accessPolicy;

    public NotificationEventRest(ProcessNotificationEventUseCase eventUseCase, NotificationEventRestMapper mapper,
                                 NotificationsAccessPolicy accessPolicy) {
        this.eventUseCase = eventUseCase;
        this.mapper = mapper;
        this.accessPolicy = accessPolicy;
    }

    @Operation(summary = "List events")
    @GetMapping
    public Flux<NotificationEventResponse> listEvents(
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_LIMIT);
        return accessPolicy.requireManager()
                .thenMany(eventUseCase.listAuthorizedEvents(window).map(mapper::toResponse));
    }

    @Operation(summary = "Ingest event")
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<IngestNotificationEventResponse> ingestEvent(
            @Valid @RequestBody IngestNotificationEventRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false)
            @jakarta.validation.constraints.Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.IDEMPOTENCY_KEY_PATTERN) String ingestionKey) {
        return eventUseCase.ingestEvent(request.eventType(), request.sourceService(), pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.EventPayloadRestMapper.toDomain(request.payload()), ingestionKey)
                .thenReturn(new IngestNotificationEventResponse("accepted", request.eventType()));
    }
}
