package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.NotNull;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AuthenticateMobileUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.CreateMobileAccessRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAccessRequestResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAccessStatusResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAuthTokenResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileDeviceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileSessionResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.MobileRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.MobileDeviceRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.MobileRefreshRequest;
import jakarta.validation.Valid;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/mobile")
public class MobileAuthRest {

    private final AuthenticateMobileUseCase mobileAuth;
    private final MobileRestMapper mapper;

    public MobileAuthRest(AuthenticateMobileUseCase mobileAuth, MobileRestMapper mapper) {
        this.mobileAuth = mobileAuth;
        this.mapper = mapper;
    }

    @Operation(summary = "Request access")
    @PostMapping("/auth/access-requests")
    public Mono<ResponseEntity<MobileAccessRequestResponse>> requestAccess(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @Valid @RequestBody CreateMobileAccessRequest request) {
        return mobileAuth.requestAccess(
                        request.getPhoneNumber(),
                        request.getNationalId(),
                        request.getDeviceName(),
                        request.getDeviceId(),
                        request.getPlatform())
                .map(mapper::toAccessRequest).map(value -> ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(value));
    }

    @Operation(summary = "Get access status")
    @GetMapping("/auth/access-requests/{requestId}/status")
    public Mono<ResponseEntity<MobileAccessStatusResponse>> getAccessStatus(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @ValidUuid UUID requestId,
            @RequestHeader(value = "X-Mobile-Access-Proof", required = false) String requestProof) {
        return mobileAuth.getAccessStatus(requestId, requestProof)
                .map(saved -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(new MobileAccessStatusResponse(saved.getStatus())));
    }

    @Operation(summary = "Enter access")
    @PostMapping("/auth/access-requests/{requestId}/enter")
    public Mono<ResponseEntity<MobileAuthTokenResponse>> enterAccess(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @PathVariable @ValidUuid UUID requestId,
            @RequestHeader(value = "X-Mobile-Access-Proof", required = false) String requestProof) {
        return mobileAuth.enterAccess(requestId, requestProof)
                .map(mapper::toToken).map(value -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value));
    }

    @Operation(summary = "Refresh")
    @PostMapping("/auth/refresh")
    public Mono<ResponseEntity<MobileAuthTokenResponse>> refresh(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @Valid @RequestBody MobileRefreshRequest request) {
        return mobileAuth.refreshToken(request.getRefreshToken())
                .map(mapper::toToken).map(value -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value));
    }

    @Operation(summary = "Logout")
    @PostMapping("/auth/logout")
    public Mono<ResponseEntity<Void>> logout(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal) {
        if (principal instanceof Jwt jwt) {
            UUID sessionId = parseSessionId(jwt.getClaimAsString("session_id"));
            if (sessionId != null) {
                return SelfServiceIdentity.currentUser().flatMap(actor -> mobileAuth.logout(sessionId, actor))
                        .thenReturn(ResponseEntity.noContent().build());
            }
        }
        return Mono.just(ResponseEntity.noContent().build());
    }

    /** session_id es opcional; un valor que no se puede traducir se trata como ausente. */
    private static UUID parseSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return null;
        try {
            return UUID.fromString(sessionId.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Operation(summary = "Get sessions")
    @GetMapping("/sessions")
    public Flux<MobileSessionResponse> getSessions(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal) {
        return SelfServiceIdentity.currentUser().flatMapMany(userId -> mobileAuth.getActiveSessions(userId)).map(mapper::toSession);
    }

    @Operation(summary = "Close session")
    @DeleteMapping("/sessions/{sessionId}")
    public Mono<ResponseEntity<Void>> closeSession(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal, @PathVariable @NotNull @ValidUuid UUID sessionId) {
        return SelfServiceIdentity.currentUser().flatMap(userId -> mobileAuth.closeSession(sessionId, userId))
                .thenReturn(ResponseEntity.noContent().build());
    }

    @Operation(summary = "Get devices")
    @GetMapping("/devices")
    public Flux<MobileDeviceResponse> getDevices(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal) {
        return SelfServiceIdentity.currentUser().flatMapMany(userId -> mobileAuth.getDevices(userId)).map(mapper::toDevice);
    }

    @Operation(summary = "Update device")
    @PutMapping("/devices/{deviceId}")
    public Mono<ResponseEntity<Void>> updateDevice(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal, @PathVariable @NotNull @ValidUuid UUID deviceId, @Valid @RequestBody MobileDeviceRequest request) {
        return SelfServiceIdentity.currentUser().flatMap(userId -> mobileAuth.updateDevice(deviceId, userId, request.getDeviceName(), request.getTrusted()))
                .thenReturn(ResponseEntity.ok().build());
    }

    @Operation(summary = "Remove device")
    @DeleteMapping("/devices/{deviceId}")
    public Mono<ResponseEntity<Void>> removeDevice(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @AuthenticationPrincipal Object principal, @PathVariable @NotNull @ValidUuid UUID deviceId) {
        return SelfServiceIdentity.currentUser().flatMap(userId -> mobileAuth.removeDevice(deviceId, userId))
                .thenReturn(ResponseEntity.noContent().build());
    }

}
