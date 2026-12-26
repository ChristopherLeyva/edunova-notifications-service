package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.support.FailureChain;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.justification.JustificationEligibility;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.justification.JustificationNotifier;
import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageJustificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.CreateJustificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.EligibleAbsenceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.JustificationResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.RejectJustificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AttendanceClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.JustificationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class JustificationService implements ManageJustificationUseCase {

    private static final Logger log = LoggerFactory.getLogger(JustificationService.class);

    private static final java.util.Set<UserRole> MANAGER_ROLES = java.util.EnumSet.of(UserRole.ADMIN, UserRole.DIRECTOR,
            UserRole.COORDINATOR, UserRole.SECRETARY, UserRole.DEVELOPER);
    private static final String APPROVAL_REASON = "Justificación aprobada desde la app (evidencia revisada)";

    private final JustificationRepositoryPort repository;
    private final AttendanceClientPort attendanceClient;
    private final UserClientPort userServiceClient;
    private final CallerClientPort identityProvider;
    private final BusinessErrors failures;
    private final JustificationEligibility eligibility;
    private final JustificationNotifier notifier;

    public JustificationService(JustificationRepositoryPort repository,
                                AttendanceClientPort attendanceClient,
                                UserClientPort userServiceClient,
                                SendNotificationUseCase sendUseCase,
                                CallerClientPort identityProvider, BusinessErrors failures) {
        this.repository = repository;
        this.attendanceClient = attendanceClient;
        this.userServiceClient = userServiceClient;
        this.identityProvider = identityProvider;
        this.failures = failures;
        this.eligibility = new JustificationEligibility(userServiceClient, failures);
        this.notifier = new JustificationNotifier(userServiceClient, sendUseCase, log);
    }

    @Override
    public Mono<List<EligibleAbsenceResult>> listEligibleAbsences(UUID parentId) {
        return userServiceClient.getParentChildren(parentId)
                .flatMapMany(Flux::fromIterable)
                .concatMap(child -> identityProvider.resolveWithTenant()
                        .flatMap(a -> attendanceClient.getAbsencesByStudent(
                                child.toString(), parentId, a.role(), a.tenantId())))
                .flatMap(Flux::fromIterable)
                .filter(AttendanceRecord::isAbsence)
                .filter(att -> att.date() != null && !att.date().isBefore(eligibility.earliestEligibleDate()))
                .filterWhen(att -> repository.findPendingByAttendanceId(att.id())
                        .map(pendingRequest -> false)
                        .defaultIfEmpty(true))
                .map(att -> new EligibleAbsenceResult(
                        att.id(),
                        eligibility.studentIdOf(att),
                        att.studentName(),
                        att.date(),
                        eligibility.deadlineFor(att.date())))
                .distinct(EligibleAbsenceResult::attendanceId)
                .collectList()
                .map(list -> list.stream()
                        .sorted((a, b) -> b.date().compareTo(a.date()))
                        .toList());
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Mono<JustificationResult> create(UUID parentId, CreateJustificationCommand request, UUID tenantId) {
        return Mono.defer(() -> {
            UUID id = UUID.randomUUID();
            return identityProvider.resolveWithTenant().flatMap(actor -> auditMutation("CREATE", id, actor,
                    Mono.defer(() -> createAs(actor, id, parentId, request, tenantId))));
        });
    }

    private Mono<JustificationResult> createAs(Caller actor, UUID id, UUID parentId,
                                               CreateJustificationCommand request, UUID tenantId) {
        UUID school = requireParentScope(actor, parentId, tenantId);
        return attendanceClient.getAttendance(request.getAttendanceId(), actor.userId(), actor.role(), actor.tenantId())
                .switchIfEmpty(Mono.error(failures.notFound("Asistencia no encontrada")))
                .flatMap(att -> eligibility.validate(att, actor.userId())
                        .then(Mono.defer(() -> rejectDuplicate(request.getAttendanceId())))
                        .then(Mono.defer(() -> persistJustification(id, att, actor.userId(), request, school))))
                .flatMap(saved -> notifier.notifyStaff(saved).thenReturn(saved))
                .map(JustificationResult::from);
    }

    /** Solo el propio apoderado, desde su sede, puede pedir la justificación. */
    private UUID requireParentScope(Caller actor, UUID parentId, UUID tenantId) {
        UUID school = parseUuid(actor.tenantId()).orElseThrow(() -> failures.forbidden("Se requiere una institución válida"));
        if (!parentId.equals(actor.userId()) || (tenantId != null && !school.equals(tenantId))) {
            throw failures.forbidden("Se requiere la identidad del apoderado y su sede");
        }
        return school;
    }

    private Mono<Void> rejectDuplicate(Long attendanceId) {
        return repository.findPendingByAttendanceId(attendanceId)
                .flatMap(duplicate -> Mono.error(failures.conflict("Ya existe una solicitud pendiente para esta falta")));
    }

    private Mono<Justification> persistJustification(UUID id, AttendanceRecord att, UUID parentId,
                                                     CreateJustificationCommand request, UUID tenantId) {
        Justification entity = Justification.request(id, att.id(), eligibility.studentIdOf(att), att.studentName(),
                parentId, att.date(), request.getNote(), request.getEvidenceUrl(), tenantId,
                LocalDateTime.now(BUSINESS_ZONE));
        return repository.save(entity);
    }

    @Override
    public Mono<List<JustificationResult>> listOwnJustifications(UUID parentId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window) {
        return window.apply(identityProvider.resolveWithTenant().flatMapMany(actor -> {
                    if (!parentId.equals(actor.userId()) || !actor.hasTenant()) {
                        return Flux.error(failures.forbidden("Se requiere la identidad del apoderado y su sede"));
                    }
                    return repository.findByParentId(parentId)
                            .filter(request -> actor.tenantId().equals(String.valueOf(request.getTenantId())));
                }))
                .map(JustificationResult::from)
                .collectList();
    }

    @Override
    public Mono<List<JustificationResult>> listPendingJustifications(UUID tenantId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window) {
        return window.apply(requireManager(null).flatMapMany(actor -> repository.findPending(
                        actor.isGlobalAdmin() ? tenantId : UUID.fromString(actor.tenantId()))))
                .map(JustificationResult::from)
                .collectList();
    }

    /**
     * Reclama la solicitud primero (evita una doble aprobación concurrente) y, si attendance
     * no puede aplicar F → J, la devuelve a pendiente. Al aprobar, vg-ms-attendance guarda
     * F → J con su auditoría y envía su propio aviso de falta justificada.
     */
    @Override
    public Mono<JustificationResult> approve(UUID id, UUID staffUserId) {
        return identityProvider.resolveWithTenant().flatMap(actor ->
                auditMutation("APPROVE", id, actor, findPendingJustification(id, staffUserId, actor)
                        .flatMap(justification -> applyStatus(justification, Justification.STATUS_APPROVED, null, staffUserId))
                        .flatMap(saved -> justifyAttendance(saved, staffUserId))
                        .map(JustificationResult::from)));
    }

    private Mono<Justification> justifyAttendance(Justification saved, UUID staffUserId) {
        return updateAttendance(saved.getAttendanceId(), saved.getNote(), saved.getEvidenceUrl(), APPROVAL_REASON, staffUserId)
                .thenReturn(saved)
                .onErrorResume(error -> repository.revertApproval(saved.getId())
                        .onErrorMap(revertError -> {
                            log.error("No se pudo revertir la aprobación de solicitud {} errorType={}",
                                    saved.getId(), revertError.getClass().getSimpleName());
                            return FailureChain.withSecondary(error, revertError);
                        })
                        .then(Mono.error(error)));
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Mono<JustificationResult> reject(UUID id, UUID staffUserId, RejectJustificationCommand request) {
        return identityProvider.resolveWithTenant().flatMap(actor ->
                auditMutation("REJECT", id, actor, findPendingJustification(id, staffUserId, actor)
                .flatMap(justification -> applyStatus(justification, Justification.STATUS_REJECTED,
                                request.getReason().trim(), staffUserId)
                        .flatMap(saved -> notifier.notifyRejection(saved).thenReturn(saved)))
                .map(JustificationResult::from)));
    }

    private Mono<Justification> findPendingJustification(UUID id, UUID staffUserId, Caller actor) {
        return requireManager(actor, staffUserId).then(Mono.defer(() -> repository.findById(id)
                .filter(request -> actor.tenantId().equals(String.valueOf(request.getTenantId())))))
                .switchIfEmpty(Mono.error(failures.notFound("Solicitud no encontrada")))
                .flatMap(justification -> Justification.STATUS_PENDING.equals(justification.getStatus())
                        ? Mono.just(justification)
                        : Mono.error(failures.conflict("La solicitud ya fue procesada")));
    }

    private Mono<Caller> requireManager(UUID userId) {
        return identityProvider.resolveWithTenant().flatMap(actor -> requireManager(actor, userId));
    }

    private Mono<Caller> requireManager(Caller actor, UUID userId) {
        boolean manager = UserRole.parse(actor.role()).filter(MANAGER_ROLES::contains).isPresent();
        if (!manager || (userId != null && !userId.equals(actor.userId()))
                || parseUuid(actor.tenantId()).isEmpty()) {
            return Mono.error(failures.forbidden("Operación reservada al personal gestor con sede"));
        }
        return Mono.just(actor);
    }

    private <T> Mono<T> auditMutation(String action, UUID id, Caller actor, Mono<T> operation) {
        String tenant = parseUuid(actor.tenantId()).map(UUID::toString).orElse("none");
        return operation
                .doOnNext(result -> log.info("Justification audit action={} id={} actor={} tenant={} outcome=SUCCESS",
                        action, id, actor.userId(), tenant))
                .doOnError(error -> log.warn("Justification audit action={} id={} actor={} tenant={} outcome=FAILED errorType={}",
                        action, id, actor.userId(), tenant, error.getClass().getSimpleName()))
                .doOnCancel(() -> log.warn("Justification audit action={} id={} actor={} tenant={} outcome=CANCELLED",
                        action, id, actor.userId(), tenant));
    }

    private Mono<Justification> applyStatus(Justification justification, String status,
                                                     String rejectionReason, UUID staffUserId) {
        justification.review(status, rejectionReason, staffUserId, LocalDateTime.now(BUSINESS_ZONE));
        return repository.updateStatus(justification)
                .switchIfEmpty(Mono.error(failures.conflict(
                        "La solicitud ya fue procesada por otro usuario")));
    }

    /** Aplica la justificacion en attendance con el rol y la sede del llamante real. */
    private Mono<Void> updateAttendance(Long attendanceId, String note, String evidenceUrl,
                                        String reason, UUID actorUserId) {
        return identityProvider.resolveWithTenant()
                .flatMap(a -> attendanceClient.justify(
                        attendanceId, note, evidenceUrl, reason, actorUserId, a.role(), a.tenantId()));
    }

    public Mono<String> uploadEvidence(UUID actorUserId, String filename, String contentType, byte[] content) {
        return Mono.fromRunnable(() -> pe.edu.vallegrande.vgmsnotifications.domain.model.EvidencePolicy.validate(content))
                .then(Mono.defer(() -> identityProvider.resolveWithTenant()
                .filter(actor -> actorUserId.equals(actor.userId()) && actor.hasTenant())
                .switchIfEmpty(Mono.error(failures.forbidden("Se requiere una identidad con sede")))
                .flatMap(a -> attendanceClient.uploadEvidence(
                        filename, contentType, content, actorUserId, a.role(), a.tenantId()))));
    }

    private static java.util.Optional<UUID> parseUuid(String value) {
        return JustificationEligibility.parseUuid(value);
    }
}
