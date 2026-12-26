package pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EnrollmentClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
public class BroadcastAudienceService {
    private final UserClientPort userClient;
    private final EnrollmentClientPort enrollmentClient;
    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort academics;
    private final TenantScopeClientPort tenantScope;
    private final BusinessErrors failures;
    public BroadcastAudienceService(UserClientPort userClient, EnrollmentClientPort enrollmentClient,
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort academics,
            TenantScopeClientPort tenantScope, BusinessErrors failures) {
        this.userClient = userClient;
        this.enrollmentClient = enrollmentClient;
        this.academics = academics;
        this.tenantScope = tenantScope;
        this.failures = failures;
    }
    public Mono<Void> validateSegment(BroadcastMessage attempt, List<UUID> recipients) {
        var segment = pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment.parse(attempt.getSegmentType(),
                pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment.CUSTOM);
        Integer grade = attempt.getGradeId();
        Integer section = attempt.getSectionId();
        if (segment == pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment.CUSTOM && grade == null && section == null) return Mono.empty();
        boolean valid = switch (segment) {
            case ALL -> grade == null && section == null;
            case GRADE -> grade != null && grade > 0 && section == null;
            case SECTION -> grade != null && grade > 0 && section != null && section > 0;
            default -> false;
        };
        if (!valid) return Mono.error(failures.invalid("El segmento y sus filtros no son válidos"));
        return getRecipients(segment.name(), grade, section)
                .filter(eligible -> new java.util.HashSet<>(eligible).containsAll(recipients))
                .switchIfEmpty(Mono.error(failures.forbidden("Hay destinatarios no autorizados para el segmento")))
                .then();
    }

    /** Roles cuya asignación cubre toda la sede: pueden avisar a cualquier usuario activo de ella. */
    private static final java.util.Set<pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole> INSTITUTION_WIDE_SENDERS =
            java.util.EnumSet.of(pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.ADMIN,
                    pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.DIRECTOR,
                    pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.COORDINATOR,
                    pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.SECRETARY,
                    pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.DEVELOPER);

    /**
     * Cada destinatario debe ser un usuario activo de la sede y, salvo para la gestión
     * institucional, un apoderado con al menos un estudiante vinculado: un docente no
     * puede usar el envío personalizado para escribir a personal u otros usuarios ajenos.
     */
    public Mono<Void> validateRecipients(List<UUID> recipients, UUID tenantId, String senderRole) {
        String school = tenantId.toString();
        boolean institutionWide = pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole.parse(senderRole)
                .filter(INSTITUTION_WIDE_SENDERS::contains).isPresent();
        return Flux.fromIterable(recipients)
                .flatMap(recipient -> userClient.getUserForAuthorization(recipient)
                        .filter(user -> user.active() && recipient.equals(user.id()) && school.equals(user.tenantId()))
                        .switchIfEmpty(Mono.error(failures.forbidden("Hay destinatarios no disponibles en esta sede")))
                        .then(institutionWide ? Mono.<Void>empty() : requireLinkedGuardian(recipient)), 8)
                .then();
    }

    private Mono<Void> requireLinkedGuardian(UUID recipient) {
        return userClient.getParentChildren(recipient)
                .filter(children -> children != null && !children.isEmpty())
                .switchIfEmpty(Mono.error(failures.forbidden("Solo puedes avisar a apoderados con estudiantes vinculados")))
                .then();
    }

    public Mono<Integer> academicYearFor(Integer gradeId, Integer sectionId) {
        var today = java.time.LocalDate.now(BUSINESS_ZONE);
        return tenantScope.requireTenantId().flatMap(tenant -> academics.getCatalog(tenant)
                .filter(catalog -> tenant.equals(catalog.tenantId()))
                .flatMap(catalog -> {
                    var years = catalog.grades().stream()
                            .filter(grade -> grade.active() && gradeId.equals(grade.id()))
                            .filter(grade -> sectionId == null || catalog.sections().stream().anyMatch(section ->
                                    section.active() && sectionId.equals(section.id()) && gradeId.equals(section.gradeId())))
                            .flatMap(grade -> catalog.years().stream().filter(year -> year.active()
                                    && java.util.Objects.equals(grade.academicYearId(), year.id())
                                    && year.startDate() != null && year.endDate() != null
                                    && !today.isBefore(year.startDate()) && !today.isAfter(year.endDate())))
                            .map(pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicPeriod::id).distinct().toList();
                    return years.size() == 1 ? Mono.just(years.getFirst()) : Mono.empty();
                })
                .switchIfEmpty(Mono.error(failures.invalid("El grado y la sección requieren un período vigente en esta institución"))));
    }

    public Mono<List<UUID>> getRecipients(String segmentType, Integer gradeId, Integer sectionId) {
        return switch (pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment.parse(segmentType,
                pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment.ALL)) {
            case GRADE -> {
                if (gradeId == null) {
                    yield Mono.just(Collections.emptyList());
                }
                yield academicYearFor(gradeId, null)
                        .flatMap(yearId -> enrollmentClient.getStudentsByGrade(gradeId, yearId))
                        .flatMap(this::resolveParents);
            }
            case SECTION -> {
                if (gradeId == null || sectionId == null) {
                    yield Mono.just(Collections.emptyList());
                }
                yield academicYearFor(gradeId, sectionId)
                        .flatMap(yearId -> enrollmentClient.getStudentsBySection(gradeId, sectionId, yearId))
                        .flatMap(this::resolveParents);
            }
            // User puede devolver un listado global (p. ej. cuando cierra el
            // período un ADMIN). Nunca enviar avisos de una sede a otra.
            case ALL, CUSTOM -> tenantScope.currentTenantId().flatMap(scope -> {
                Mono<List<UUID>> parents = userClient.getAllParents();
                if (scope.isEmpty()) return parents;
                String school = scope.get().toString();
                return parents.flatMapMany(Flux::fromIterable)
                        .flatMapSequential(id -> userClient.getUser(id)
                                .filter(user -> school.equals(user.tenantId()))
                                .map(user -> id), 8)
                        .collectList();
            });
        };
    }

    public Mono<List<UUID>> resolveParents(List<UUID> studentIds) {
        if (studentIds.isEmpty()) {
            return Mono.just(Collections.emptyList());
        }
        return Flux.fromIterable(studentIds)
                .flatMap(userClient::getStudentGuardians)
                .flatMap(Flux::fromIterable)
                .distinct()
                .collectList();
    }
}
