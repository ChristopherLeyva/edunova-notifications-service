package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageConversationsUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationCreateRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationMessageRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationPinRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationTitleRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationEditMessageRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationMessageResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.ConversationRestMapper;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/conversations")
public class ConversationRest {

    private final ManageConversationsUseCase conversationUseCase;
    private final ConversationRestMapper mapper;

    public ConversationRest(ManageConversationsUseCase conversationUseCase, ConversationRestMapper mapper) {
        this.conversationUseCase = conversationUseCase;
        this.mapper = mapper;
    }

    @Operation(summary = "Create")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ConversationResponse> create(
            @RequestHeader(value = "Idempotency-Key", required = false)
            @Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.IDEMPOTENCY_KEY_PATTERN) String idempotencyKey,
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @Valid @RequestBody ConversationCreateRequest request) {
        return SelfServiceIdentity.verifiedUser(request.getCreatedBy())
                .flatMap(actor -> conversationUseCase.createConversation(request.getTitle(), request.getType(),
                        actor, request.getParticipants().toArray(UUID[]::new), idempotencyKey))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "List")
    @GetMapping
    public Flux<ConversationResponse> list(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestParam @NotNull @ValidUuid UUID userId, @RequestParam(defaultValue = "false")
            @Pattern(regexp = "true|false", message = "deleted debe ser true o false") String deleted,
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT);
        return validateDeletedFormat(deleted).then(SelfServiceIdentity.verifiedUser(userId))
                .flatMapMany(actor -> conversationUseCase.listConversations(actor, deleted, window))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public Mono<ConversationResponse> get(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.getConversation(id, actor)).map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Send message")
    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ConversationMessageResponse> sendMessage(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id, @Valid @RequestBody ConversationMessageRequest request) {
        return SelfServiceIdentity.verifiedUser(request.getSenderUserId())
                .flatMap(actor -> conversationUseCase.sendMessage(id, actor, request.getBody()))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Get messages")
    @GetMapping("/{id}/messages")
    public Flux<ConversationMessageResponse> getMessages(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id, @RequestParam(defaultValue = "false")
            @Pattern(regexp = "true|false", message = "deleted debe ser true o false") String deleted) {
        return validateDeletedFormat(deleted).then(SelfServiceIdentity.currentUser())
                .flatMapMany(actor -> conversationUseCase.listMessages(id, actor, deleted))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Mark read")
    @PutMapping("/{id}/read")
    public Mono<Void> markRead(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id, @RequestParam @NotNull @ValidUuid UUID userId) {
        return SelfServiceIdentity.verifiedUser(userId)
                .flatMap(actor -> conversationUseCase.markMessagesRead(id, actor));
    }

    @Operation(summary = "Pin")
    @PutMapping("/{id}/pin")
    public Mono<Void> pin(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id, @Valid @RequestBody ConversationPinRequest request) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.pinConversation(id, request.getPinned(), actor));
    }

    @Operation(summary = "Delete")
    @DeleteMapping("/{id}/trash")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID id) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.deleteConversation(id, actor));
    }

    @Operation(summary = "Update")
    @PutMapping("/{id}")
    public Mono<ConversationResponse> update(@PathVariable @NotNull @ValidUuid UUID id, @Valid @RequestBody ConversationTitleRequest request) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.updateConversation(id, request.getTitle(), actor))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Restore")
    @PutMapping("/{id}/restore")
    public Mono<ConversationResponse> restore(@PathVariable @NotNull @ValidUuid UUID id) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.restoreConversation(id, actor))
                .map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Edit message")
    @PutMapping("/{id}/messages/{messageId}")
    public Mono<ConversationMessageResponse> editMessage(@PathVariable @NotNull @ValidUuid UUID id, @PathVariable @NotNull @ValidUuid UUID messageId,
            @Valid @RequestBody ConversationEditMessageRequest request) {
        return conversationUseCase.editMessage(id, messageId, request.getBody()).map(mapper::toLifecycleResponse);
    }

    @Operation(summary = "Delete message")
    @DeleteMapping("/{id}/messages/{messageId}/trash")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteMessage(@PathVariable @NotNull @ValidUuid UUID id, @PathVariable @NotNull @ValidUuid UUID messageId) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.deleteMessage(id, messageId, actor));
    }

    @Operation(summary = "Restore message")
    @PutMapping("/{id}/messages/{messageId}/restore")
    public Mono<ConversationMessageResponse> restoreMessage(@PathVariable @NotNull @ValidUuid UUID id, @PathVariable @NotNull @ValidUuid UUID messageId) {
        return SelfServiceIdentity.currentUser()
                .flatMap(actor -> conversationUseCase.restoreMessage(id, messageId, actor))
                .map(mapper::toLifecycleResponse);
    }

    private Mono<Void> validateDeletedFormat(String value) {
        return "true".equals(value) || "false".equals(value) ? Mono.empty()
                : Mono.error(new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY, "deleted debe ser true o false"));
    }
}
