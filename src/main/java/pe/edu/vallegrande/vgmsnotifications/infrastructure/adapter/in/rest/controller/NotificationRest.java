package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import jakarta.validation.constraints.NotNull;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.HistoryResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.PagedResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.SendResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.NotificationRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.BusinessRoles;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity;
import jakarta.validation.Valid;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationRest {

    private final SendNotificationUseCase sendService;

    public NotificationRest(SendNotificationUseCase sendService) {
        this.sendService = sendService;
    }

    @Operation(summary = "Send")
    @PostMapping("/deliveries")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<SendResponse> send(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @Valid @RequestBody SendRequest request) {
        return sendService.send(NotificationRestMapper.toDomain(request)).map(NotificationRestMapper::toResponse);
    }

    /** Historial completo de notificaciones enviadas (gestores). */
    @Operation(summary = "Get all history")
    @GetMapping("/history")
    public Mono<PagedResponse<HistoryResponse>> getAllHistory(
            @RequestParam(name = "page", defaultValue = "0") @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_PAGE_SIZE_TEXT) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) int size) {
        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(new UnauthenticatedException("Se requiere un usuario autenticado")))
                .flatMap(ctx -> {
                    var auth = ctx.getAuthentication();
                    if (auth == null || !auth.isAuthenticated()) {
                        return Mono.error(new UnauthenticatedException("Se requiere un usuario autenticado"));
                    }
                    String role = BusinessRoles.resolve(auth.getAuthorities(), null);
                    return RequestTenant.getCurrentTenantId()
                            .flatMap(scope -> sendService.getAllHistory(page, size, scope.orElse(null), role))
                            .map(NotificationRestMapper::toResponse);
                });
    }

    @Operation(summary = "Get history")
    @GetMapping("/history/users/{userId}")
    public Mono<PagedResponse<HistoryResponse>> getHistory(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @NotNull @ValidUuid UUID userId,
            @RequestParam(name = "page", defaultValue = "0") @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_PAGE_SIZE_TEXT) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) int size) {
        return SelfServiceIdentity.verifiedUser(userId)
                .flatMap(actor -> sendService.getHistory(actor, page, size))
                .map(NotificationRestMapper::toResponse);
    }
}
