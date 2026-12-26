package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import jakarta.validation.constraints.NotNull;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetInboxUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.InboxEntryResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.InboxCountRestResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.InboxRestMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

// Spring WebFlux 6.1+ validates constrained handler parameters natively (no AOP @Validated).
@RestController
@RequestMapping("/api/v1/notifications/inbox")
public class NotificationInboxRest {

    private final GetInboxUseCase inboxService;
    private final InboxRestMapper mapper;

    public NotificationInboxRest(GetInboxUseCase inboxService, InboxRestMapper mapper) {
        this.inboxService = inboxService;
        this.mapper = mapper;
    }

    @Operation(summary = "List")
    @GetMapping("/users/{userId}")
    public Flux<InboxEntryResponse> list(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID userId,
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        int safeLimit = limit != null ? limit : pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_PAGE_SIZE;
        int safeOffset = offset != null ? offset : 0;
        return SelfServiceIdentity.verifiedUser(userId)
                .flatMapMany(actor -> inboxService.getInbox(actor, safeLimit, safeOffset))
                .map(mapper::toResponse);
    }

    @Operation(summary = "Count")
    @GetMapping("/users/{userId}/count")
    public Mono<InboxCountRestResponse> count(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID userId) {
        return SelfServiceIdentity.verifiedUser(userId)
                .flatMap(actor -> inboxService.countInbox(actor)).map(mapper::toResponse);
    }

    @Operation(summary = "Mark read")
    @PutMapping("/{id}/read")
    public Mono<InboxEntryResponse> markRead(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id,
            @RequestParam @NotNull @ValidUuid UUID userId) {
        return SelfServiceIdentity.verifiedUser(userId).flatMap(actor -> inboxService.markRead(id, actor))
                .map(mapper::toResponse);
    }

    @Operation(summary = "Mark all read")
    @PutMapping("/read-all")
    public Mono<Void> markAllRead(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestParam @NotNull @ValidUuid UUID userId) {
        return SelfServiceIdentity.verifiedUser(userId).flatMap(actor -> inboxService.markAllRead(actor)).then();
    }

}
