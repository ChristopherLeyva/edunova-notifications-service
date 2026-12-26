package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.AuthenticatedUserId;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AuthenticateMobileUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAccessDetailResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.MobileRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/access-requests")
public class AdminMobileAccessRest {

    private final AuthenticateMobileUseCase mobileAuth;
    private final MobileRestMapper mapper;
    private final NotificationsAccessPolicy accessPolicy;

    public AdminMobileAccessRest(AuthenticateMobileUseCase mobileAuth, MobileRestMapper mapper,
                                 NotificationsAccessPolicy accessPolicy) {
        this.mobileAuth = mobileAuth;
        this.mapper = mapper;
        this.accessPolicy = accessPolicy;
    }

    @Operation(summary = "List")
    @GetMapping
    public Flux<MobileAccessDetailResponse> list(
            @RequestParam(required = false)
            @Pattern(regexp = "(?i:PENDING|APPROVED|REJECTED|EXPIRED)|\\s*") String status,
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT);
        return accessPolicy.requireAccessApprover()
                .flatMapMany(scope -> mobileAuth.listAccessRequests(status, scope.orElse(null), window))
                .map(mapper::toAccessDetail);
    }

    @Operation(summary = "Approve")
    @PostMapping("/{requestId}/approve")
    public Mono<ResponseEntity<MobileAccessDetailResponse>> approve(
            @AuthenticationPrincipal Object principal,
            @PathVariable @NotNull @ValidUuid UUID requestId) {
        UUID adminUserId = AuthenticatedUserId.resolve(principal);
        return accessPolicy.requireAccessApprover()
                .flatMap(scope -> mobileAuth.approveAccessRequest(requestId, adminUserId, scope.orElse(null)))
                .map(mapper::toAccessDetail).map(value -> ResponseEntity.status(HttpStatus.CREATED).body(value));
    }

    @Operation(summary = "Reject")
    @PostMapping("/{requestId}/reject")
    @ResponseStatus(HttpStatus.OK)
    public Mono<MobileAccessDetailResponse> reject(
            @AuthenticationPrincipal Object principal,
            @PathVariable @NotNull @ValidUuid UUID requestId) {
        UUID adminUserId = AuthenticatedUserId.resolve(principal);
        return accessPolicy.requireAccessApprover()
                .flatMap(scope -> mobileAuth.rejectAccessRequest(requestId, adminUserId, scope.orElse(null)))
                .map(mapper::toAccessDetail);
    }
}
