package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileSessionIdentityResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.InternalMobileSessionRestMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.IntrospectMobileSessionUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.IntrospectMobileSessionRequest;
import reactor.core.publisher.Mono;

@RestController
public class InternalMobileSessionRest {
    private final IntrospectMobileSessionUseCase sessions;
    public InternalMobileSessionRest(IntrospectMobileSessionUseCase sessions) { this.sessions = sessions; }

    /** Ruta vigente; la anterior en plural se mantiene mientras el gateway migra. */
    public static final String INTROSPECTION_PATH = "/api/v1/internal/mobile/session-introspection";
    public static final String LEGACY_INTROSPECTION_PATH = "/api/v1/internal/mobile/session-introspections";

    @Operation(summary = "Introspect")
    @PostMapping({INTROSPECTION_PATH, LEGACY_INTROSPECTION_PATH})
    public Mono<ResponseEntity<MobileSessionIdentityResponse>> introspect(
            @Valid @RequestBody IntrospectMobileSessionRequest request) {
        return sessions.introspect(request.getToken()).map(InternalMobileSessionRestMapper::toResponse)
                .map(identity -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(identity));
    }
}
