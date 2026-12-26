package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AcknowledgeNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConfirmNotificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.RespondNotificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.AcknowledgmentCheckResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.AcknowledgmentResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.AcknowledgmentStatsResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.NotificationReplyDetailResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.NotificationReplyResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.AcknowledgmentRestMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/acknowledgments")
public class AcknowledgmentRest {

    private final AcknowledgeNotificationUseCase ackUseCase;
    private final AcknowledgmentRestMapper mapper;
    private final NotificationsAccessPolicy accessPolicy;

    public AcknowledgmentRest(AcknowledgeNotificationUseCase ackUseCase, AcknowledgmentRestMapper mapper,
                              NotificationsAccessPolicy accessPolicy) {
        this.ackUseCase = ackUseCase;
        this.mapper = mapper;
        this.accessPolicy = accessPolicy;
    }

    @Operation(summary = "Acknowledge")
    @PostMapping("/{notificationId}/confirm")
    @ResponseStatus(HttpStatus.OK)
    public Mono<AcknowledgmentResponse> acknowledge(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID notificationId, @Valid @RequestBody ConfirmNotificationRequest request) {
        return SelfServiceIdentity.verifiedUser(request.userId())
                .flatMap(actor -> ackUseCase.acknowledge(notificationId, actor))
                .thenReturn(new AcknowledgmentResponse("confirmed", notificationId));
    }

    @Operation(summary = "Respond")
    @PostMapping("/{notificationId}/respond")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<NotificationReplyResponse> respond(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID notificationId, @Valid @RequestBody RespondNotificationRequest request) {
        String responseType = request.responseType();
        String responseText = request.responseText() != null ? request.responseText() : "";
        return SelfServiceIdentity.verifiedUser(request.userId())
                .flatMap(actor -> ackUseCase.respond(notificationId, actor, responseType, responseText))
                .thenReturn(new NotificationReplyResponse("responded", notificationId, responseType));
    }

    @Operation(summary = "Check")
    @GetMapping("/{notificationId}/check")
    public Mono<AcknowledgmentCheckResponse> check(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID notificationId, @RequestParam @NotNull @ValidUuid UUID userId) {
        return SelfServiceIdentity.verifiedUser(userId)
                .flatMap(actor -> ackUseCase.isAcknowledged(notificationId, actor))
                .map(ack -> new AcknowledgmentCheckResponse(ack, notificationId));
    }

    @Operation(summary = "Get responses")
    @GetMapping("/{notificationId}/responses")
    public Flux<NotificationReplyDetailResponse> getResponses(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID notificationId,
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_LIMIT);
        return accessPolicy.requireManager()
                .thenMany(ackUseCase.getResponses(notificationId, window).map(mapper::toResponse));
    }

    @Operation(summary = "Get stats")
    @GetMapping("/{notificationId}/stats")
    public Mono<AcknowledgmentStatsResponse> getStats(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID notificationId) {
        return accessPolicy.requireManager()
                .then(ackUseCase.getResponseCount(notificationId)
                        .map(count -> new AcknowledgmentStatsResponse(notificationId, count)));
    }
}
