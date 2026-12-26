package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import jakarta.validation.constraints.NotNull;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageJustificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.CreateJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EligibleAbsenceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.JustificationResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.RejectJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.JustificationRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import jakarta.validation.Valid;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.UploadEvidenceRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

/**
 * Justificaciones de faltas: la pide el apoderado desde la APK, la aprueba el
 * personal; al aprobar se aplica F → J en vg-ms-attendance vía su API existente.
 * Vive bajo /api/v1/mobile/justifications porque el gateway ya enruta /api/v1/mobile/**
 * hacia notifications (reglas finas aquí, no en el gateway).
 */
@RestController
@RequestMapping("/api/v1/mobile/justifications")
public class JustificationRest {

    private final ManageJustificationUseCase useCase;
    private final NotificationsAccessPolicy accessPolicy;

    public JustificationRest(ManageJustificationUseCase useCase, NotificationsAccessPolicy accessPolicy) {
        this.useCase = useCase;
        this.accessPolicy = accessPolicy;
    }

    /** Faltas de mis hijos que aún puedo justificar (apoderado). */
    @Operation(summary = "List eligible absences")
    @GetMapping("/absences")
    public Mono<List<EligibleAbsenceResponse>> listEligibleAbsences() {
        return withUser(userId -> useCase.listEligibleAbsences(userId))
                .map(values -> values.stream().map(JustificationRestMapper::toResponse).toList());
    }

    @Operation(summary = "Create")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<JustificationResponse> create(@Valid @RequestBody CreateJustificationRequest request) {
        return RequestTenant.getCurrentTenantId()
                .flatMap(tenant -> withUser(
                         userId -> useCase.create(userId, JustificationRestMapper.toDomain(request), tenant.orElse(null))))
                .map(JustificationRestMapper::toResponse);
    }

    @Operation(summary = "List own justifications")
    @GetMapping("/my")
    public Mono<List<JustificationResponse>> listOwnJustifications(
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_LIMIT);
        return withUser(userId -> useCase.listOwnJustifications(userId, window))
                .map(values -> values.stream().map(JustificationRestMapper::toResponse).toList());
    }

    @Operation(summary = "List pending justifications")
    @GetMapping("/pending")
    public Mono<List<JustificationResponse>> listPendingJustifications(
            @RequestParam(name = "limit", required = false) @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.MAX_LIMIT) Integer limit,
            @RequestParam(name = "offset", required = false) @jakarta.validation.constraints.Min(0) Integer offset) {
        pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window = pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.of(limit, offset, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.DEFAULT_LIMIT);
        return withStaff(staff -> RequestTenant.getCurrentTenantId()
                .flatMap(tenant -> useCase.listPendingJustifications(tenant.orElse(null), window)))
                .map(values -> values.stream().map(JustificationRestMapper::toResponse).toList());
    }

    @Operation(summary = "Approve")
    @PostMapping("/{id}/approve")
    @ResponseStatus(HttpStatus.OK)
    public Mono<JustificationResponse> approve(@PathVariable @NotNull @ValidUuid UUID id) {
        return withStaff(staff -> useCase.approve(id, staff)).map(JustificationRestMapper::toResponse);
    }

    @Operation(summary = "Reject")
    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.OK)
    public Mono<JustificationResponse> reject(@PathVariable @NotNull @ValidUuid UUID id,
                                                 @Valid @RequestBody RejectJustificationRequest request) {
        return withStaff(staff -> useCase.reject(id, staff, JustificationRestMapper.toDomain(request)))
                .map(JustificationRestMapper::toResponse);
    }

    /** Sube la evidencia (foto/PDF) al endpoint existente de attendance y devuelve la URL. */
    @Operation(summary = "Upload evidence")
    @PostMapping(value = "/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EvidenceUploadResponse> uploadEvidence(
            @Valid @RequestBody Mono<UploadEvidenceRequest> request) {
        return withUser(userId -> request
                .flatMap(value -> useCase.uploadEvidence(userId, value.filename(), value.contentType(), value.content()))
                .map(url -> new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EvidenceUploadResponse(url, "true")));
    }

    private <T> Mono<T> withUser(java.util.function.Function<UUID, Mono<T>> action) {
        return pe.edu.vallegrande.vgmsnotifications.infrastructure.security.SelfServiceIdentity.currentUser().flatMap(action);
    }

    private <T> Mono<T> withStaff(java.util.function.Function<UUID, Mono<T>> action) {
        return accessPolicy.requireJustificationStaff().flatMap(action);
    }

}
