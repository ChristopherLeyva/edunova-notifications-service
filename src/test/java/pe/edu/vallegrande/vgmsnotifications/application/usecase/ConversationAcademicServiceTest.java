package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.UUID;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ConversationAcademicServiceTest {
    private final UUID school = UUID.randomUUID(), student = UUID.randomUUID();
    private final AcademicClientPort academics = mock(AcademicClientPort.class);
    private final EnrollmentClientPort enrollments = mock(EnrollmentClientPort.class);
    private final ConversationAcademicService service = new ConversationAcademicService(academics, enrollments);

    private ConversationContextResult context(List<ConversationChild> children) {
        return new ConversationContextResult(UUID.randomUUID(),
                new InstitutionProfile(school, "TEST", "Colegio", null, null, null, null, null, null, true),
                List.of(new ConversationParticipant(UUID.randomUUID(), "Ana", "Pérez", "Ana Pérez", "PARENT",
                        null, true, children)));
    }

    @Test
    void unavailableCatalogPreservesFamilyAndDoesNotClaimMissingEnrollment() {
        var context = context(List.of(new ConversationChild(student, "José Pérez", null, "MOTHER", true)));
        when(academics.getCatalog(school)).thenReturn(Mono.error(new DependencyUnavailableException("No disponible")));
        StepVerifier.create(service.enrich(context)).assertNext(result -> {
            assertThat(result.conversationId()).isEqualTo(context.conversationId());
            var child = result.participants().get(0).children().get(0);
            assertThat(child.fullName()).isEqualTo("José Pérez");
            assertThat(child.academic().status()).isEqualTo("UNAVAILABLE");
        }).verifyComplete();
        verifyNoInteractions(enrollments);
    }

    @Test
    void contextWithoutAuthorizedChildrenMakesNoAcademicQueries() {
        var context = context(List.of());
        StepVerifier.create(service.enrich(context)).expectNext(context).verifyComplete();
        verifyNoInteractions(academics, enrollments);
    }

    @Test
    void placementLookupDeduplicatesStudentsAcrossAuthorizedParents() {
        LocalDate today = LocalDate.now(ZoneId.of("America/Lima"));
        var catalog = new AcademicCatalog(school,
                List.of(new AcademicPeriod(1, "Vigente", today.minusDays(1), today.plusDays(1), true)),
                List.of(new AcademicGrade(2, 1, "Tercero", true)), List.of(new AcademicSection(3, 2, "A", true)));
        when(academics.getCatalog(school)).thenReturn(Mono.just(catalog));
        when(enrollments.getStudentEnrollments(student, school)).thenReturn(Mono.just(List.of(
                new StudentEnrollmentContext(student, school, 1, 2, 3, true))));
        var base = context(List.of(new ConversationChild(student, "José Pérez", null, "MOTHER", true)));
        var duplicate = new ConversationContextResult(base.conversationId(), base.institution(),
                List.of(base.participants().get(0), base.participants().get(0)));
        StepVerifier.create(service.enrich(duplicate)).assertNext(result -> {
            assertThat(result.participants()).hasSize(2);
            assertThat(result.participants().get(0).children().get(0).academic().gradeName()).isEqualTo("Tercero");
            assertThat(result.participants().get(1).children().get(0).academic().sectionName()).isEqualTo("A");
        }).verifyComplete();
        verify(enrollments).getStudentEnrollments(student, school);
    }

    @Test
    void failedEnrollmentLookupDoesNotClaimThatTheStudentIsUnenrolled() {
        when(academics.getCatalog(school)).thenReturn(Mono.just(new AcademicCatalog(school, List.of(), List.of(), List.of())));
        when(enrollments.getStudentEnrollments(student, school)).thenReturn(Mono.error(new DependencyUnavailableException("No disponible")));
        StepVerifier.create(service.enrich(context(List.of(new ConversationChild(student, "José", null, "MOTHER", true)))))
                .assertNext(result -> assertThat(result.participants().get(0).children().get(0).academic().status()).isEqualTo("UNAVAILABLE"))
                .verifyComplete();
    }
}
