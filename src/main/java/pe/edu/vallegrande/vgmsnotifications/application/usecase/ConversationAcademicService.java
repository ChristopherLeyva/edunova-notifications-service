package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.PlacementStatus;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AcademicPlacementPolicy;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.EnrichConversationAcademicContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EnrollmentClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Optional enrichment of already-authorized children; never expands family access. */
@Service
public class ConversationAcademicService implements EnrichConversationAcademicContextUseCase {
    private static final Duration ACADEMIC_CONTEXT_TIMEOUT = Duration.ofSeconds(12);
    private static final Logger log = LoggerFactory.getLogger(ConversationAcademicService.class);
    private final AcademicClientPort academics;
    private final EnrollmentClientPort enrollments;

    public ConversationAcademicService(AcademicClientPort academics, EnrollmentClientPort enrollments) {
        this.academics = academics;
        this.enrollments = enrollments;
    }

    @Override
    public Mono<ConversationContextResult> enrich(ConversationContextResult context) {
        var students = context.participants().stream().flatMap(person -> person.children().stream())
                .map(ConversationChild::id).collect(Collectors.toCollection(LinkedHashSet::new));
        if (students.isEmpty()) return Mono.just(context);
        UUID tenant = context.institution().id();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        return academics.getCatalog(tenant)
                .switchIfEmpty(Mono.error(new DependencyFailureException("Catálogo académico vacío")))
                .flatMap(catalog -> {
            if (!tenant.equals(catalog.tenantId())) {
                return Mono.error(new DependencyFailureException("El catálogo no corresponde a la institución"));
            }
            return Flux.fromIterable(students).flatMap(student -> enrollments.getStudentEnrollments(student, tenant)
                    .switchIfEmpty(Mono.error(new DependencyFailureException("Respuesta de matrícula vacía")))
                    .map(values -> Map.entry(student, AcademicPlacementPolicy.resolve(student, tenant, values, catalog, today)))
                    .onErrorResume(ConversationAcademicService::dependencyError, error -> {
                        log.warn("No se pudo confirmar la matrícula de un estudiante del contexto institucional errorType={}", error.getClass().getSimpleName());
                        return Mono.just(Map.entry(student, StudentAcademicContext.withoutPlacement(PlacementStatus.UNAVAILABLE)));
                    }), 4).collectMap(Map.Entry::getKey, Map.Entry::getValue).map(values -> withPlacements(context, values));
        }).timeout(ACADEMIC_CONTEXT_TIMEOUT).onErrorResume(ConversationAcademicService::dependencyError, error -> {
            log.warn("Contexto académico temporalmente no disponible; el contexto familiar se conserva errorType={}", error.getClass().getSimpleName());
            return Mono.just(withPlacements(context, Map.of()));
        });
    }

    private static boolean dependencyError(Throwable error) {
        return error instanceof DependencyFailureException || error instanceof DependencyUnavailableException
                || error instanceof TimeoutException;
    }

    private ConversationContextResult withPlacements(ConversationContextResult context,
            Map<UUID, StudentAcademicContext> placements) {
        return new ConversationContextResult(context.conversationId(), context.institution(),
                context.participants().stream().map(person -> new ConversationParticipant(person.id(), person.firstName(),
                        person.lastName(), person.fullName(), person.role(), person.gender(), person.active(),
                        person.children().stream().map(child -> new ConversationChild(child.id(), child.fullName(),
                                child.gender(), child.kinshipType(), child.primary(), placements.getOrDefault(child.id(),
                                        StudentAcademicContext.withoutPlacement(PlacementStatus.UNAVAILABLE)))).toList())).toList());
    }
}
