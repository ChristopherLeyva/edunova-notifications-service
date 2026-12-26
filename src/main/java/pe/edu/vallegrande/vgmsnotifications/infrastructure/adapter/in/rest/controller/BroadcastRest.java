package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import pe.edu.vallegrande.vgmsnotifications.application.mapper.BroadcastResultMapper;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendBroadcastUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.BroadcastRecipientsResponse;
import pe.edu.vallegrande.vgmsnotifications.application.dto.response.BroadcastResponse;
import pe.edu.vallegrande.vgmsnotifications.application.dto.request.BroadcastSendRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/broadcasts")
public class BroadcastRest {

    private final SendBroadcastUseCase broadcastService;
    private final NotificationsAccessPolicy accessPolicy;

    public BroadcastRest(SendBroadcastUseCase broadcastService, NotificationsAccessPolicy accessPolicy) {
        this.broadcastService = broadcastService;
        this.accessPolicy = accessPolicy;
    }

    @Operation(summary = "Send")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<BroadcastResponse> send(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false)
            @Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.IDEMPOTENCY_KEY_PATTERN) String idempotencyKey,
            @RequestParam(required = false) @Positive Integer gradeId,
            @RequestParam(required = false) @Positive Integer sectionId,
            @Valid @RequestBody BroadcastSendRequest request) {
        return accessPolicy.requireSender()
                .flatMap(actor -> broadcastService.sendBroadcast(request.getRecipientIds(), request.getNotificationType(),
                        request.getTitle(), request.getMessage(), request.getPriority(), request.getSenderUserId(),
                        request.getSegmentType(), actor, idempotencyKey, gradeId, sectionId))
                .map(BroadcastResultMapper::toResponse);
    }

    @Operation(summary = "Resolve recipients")
    @GetMapping("/recipients")
    public Mono<BroadcastRecipientsResponse> resolveRecipients(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestParam(defaultValue = "all") @Pattern(regexp = "(?i:all|grade|section)") String segment,
            @RequestParam(required = false) @Positive Integer gradeId,
            @RequestParam(required = false) @Positive Integer sectionId) {
        return accessPolicy.requireRecipientReader()
                .flatMap(actor -> broadcastService.getRecipients(segment, gradeId, sectionId)
                        .map(ids -> new BroadcastRecipientsResponse(ids, ids.size(), segment)));
    }
}
