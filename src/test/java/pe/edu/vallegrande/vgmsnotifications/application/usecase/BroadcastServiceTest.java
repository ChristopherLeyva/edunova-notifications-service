package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.BroadcastAudienceService;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EnrollmentClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.BroadcastMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BroadcastServiceTest {

    @Mock
    private NotificationInboxRepositoryPort inboxRepo;
    @Mock
    private NotificationHistoryRepositoryPort historyRepo;
    @Mock
    private BroadcastMessageRepositoryPort broadcastMsgRepo;
    @Mock
    private UserClientPort userClient;
    @Mock
    private EnrollmentClientPort enrollmentClient;

    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort academics =
            org.mockito.Mockito.mock(pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort.class);
    private BroadcastService broadcastService;

    private final UUID senderId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final Caller actor = new Caller(senderId, "DIRECTOR", schoolId.toString());

    @BeforeEach
    void setUp() {
        broadcastService = new BroadcastService(inboxRepo, historyRepo, broadcastMsgRepo, new BroadcastAudienceService(userClient, enrollmentClient, academics, () -> Mono.just(java.util.Optional.of(schoolId)), new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors()), () -> Mono.just(java.util.Optional.of(schoolId)), new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors(), transactionManager());
        when(academics.getCatalog(schoolId)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog(
                schoolId, List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicPeriod(2026, "Current period",
                        java.time.LocalDate.now().minusDays(10), java.time.LocalDate.now().plusDays(10), true)), List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicGrade(1, 2026, "Grade", true)),
                List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicSection(2, 1, "A", true)))));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(broadcastMsgRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
    }

    private org.springframework.transaction.ReactiveTransactionManager transactionManager() {
        var manager = org.mockito.Mockito.mock(org.springframework.transaction.ReactiveTransactionManager.class);
        var transaction = org.mockito.Mockito.mock(org.springframework.transaction.ReactiveTransaction.class);
        when(manager.getReactiveTransaction(any())).thenReturn(Mono.just(transaction));
        when(manager.commit(transaction)).thenReturn(Mono.empty());
        when(manager.rollback(transaction)).thenReturn(Mono.empty());
        return manager;
    }

    private void allowRecipients() {
        when(userClient.getUserForAuthorization(any())).thenAnswer(call -> Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(
                        call.getArgument(0), null, null, schoolId.toString(), true)));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "general|   |normal|",
            "general|MSG|alta|",
            "'tipo con espacios'|MSG|normal|",
            "NULL|MSG|normal|",
            "general|MSG|normal|BLANK"
    }, delimiter = '|')
    void invalidBroadcastContentIsRejectedInTheUseCaseBeforeWriting(String type, String message, String priority, String key) {
        String effectiveType = "NULL".equals(type) ? null : type;
        String body = message == null ? null : message.replace("MSG", "Mensaje de prueba");
        String idempotencyKey = "BLANK".equals(key) ? " " : key;
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), effectiveType, "Titulo",
                body, priority, senderId, "CUSTOM", actor, idempotencyKey, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class)
                .verify();
        verifyNoInteractions(inboxRepo, historyRepo, broadcastMsgRepo);
    }

    @Test
    void oversizedBroadcastMessageAndRecipientListAreRejectedBeforeWriting() {
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "Titulo",
                "x".repeat(5001), "normal", senderId, "CUSTOM", actor, null, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class).verify();
        List<UUID> tooMany = java.util.stream.Stream.generate(UUID::randomUUID).limit(501).toList();
        StepVerifier.create(broadcastService.sendBroadcast(tooMany, "general", "Titulo",
                "Mensaje", "normal", senderId, "CUSTOM", actor, null, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class).verify();
        verifyNoInteractions(inboxRepo, historyRepo, broadcastMsgRepo);
    }

    @Test
    void teacherCustomBroadcastOnlyReachesGuardiansWithLinkedStudents() {
        allowRecipients();
        var teacher = new Caller(senderId, "TEACHER", schoolId.toString());
        when(userClient.getParentChildren(parentId)).thenReturn(Mono.just(List.of()));

        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "Titulo",
                "Mensaje", "normal", senderId, "CUSTOM", teacher, null, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class).verify();
        org.mockito.Mockito.verify(inboxRepo, org.mockito.Mockito.never()).save(any());

        when(userClient.getParentChildren(parentId)).thenReturn(Mono.just(List.of(studentId)));
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "Titulo",
                "Mensaje", "normal", senderId, "CUSTOM", teacher, null, null, null))
                .expectNextCount(1).verifyComplete();
    }

    @Test
    void institutionManagementReachesActiveUsersOfTheSchoolWithoutFamilyLinks() {
        allowRecipients();
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "Titulo",
                "Mensaje", "normal", senderId, "CUSTOM", actor, null, null, null))
                .expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(userClient, org.mockito.Mockito.never()).getParentChildren(any());
    }

    @Test
    void retryWithAKnownKeyReturnsThePreviousBroadcastWithoutANewAttempt() {
        var previous = pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage.create(senderId, "DIRECTOR", "CUSTOM", "general", 1, schoolId,
                java.time.LocalDateTime.now());
        when(broadcastMsgRepo.findByDeliveryKey(schoolId, senderId, "retry-1")).thenReturn(Mono.just(previous));

        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "Titulo",
                "Mensaje", "normal", senderId, "CUSTOM", actor, "retry-1", null, null))
                .expectNext(previous).verifyComplete();
        org.mockito.Mockito.verify(broadcastMsgRepo, org.mockito.Mockito.never()).save(any());
        verifyNoInteractions(inboxRepo, historyRepo);
    }

    @Test
    void oversizedBroadcastTitleIsRejectedBeforeWriting() {
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", "x".repeat(101),
                "Message", "normal", senderId, "CUSTOM", actor, null, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class)
                .verify();
        verifyNoInteractions(inboxRepo, historyRepo, broadcastMsgRepo);
    }

    @Test
    void inboxTitleAcceptsBoundaryAndRejectsOverflow() {
        var inbox = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox.create(java.util.UUID.randomUUID(), null, null);
        inbox.setTitle("x".repeat(100));
        assertEquals(100, inbox.getTitle().length());
        org.junit.jupiter.api.Assertions.assertThrows(
                pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException.class,
                () -> inbox.setTitle("x".repeat(101)));
    }

    @Test
    void rejectsAnImpersonatedSenderBeforeCheckingRecipientsOrWriting() {
        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", null, "Aviso", null,
                        UUID.randomUUID(), "CUSTOM", actor, null, null, null))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();

        verifyNoInteractions(userClient, enrollmentClient, broadcastMsgRepo, inboxRepo, historyRepo);
    }

    @Test
    void crossInstitutionRecipientPreventsAllWrites() {
        allowRecipients();
        UUID foreignRecipient = UUID.randomUUID();
        when(userClient.getUserForAuthorization(foreignRecipient)).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(
                        foreignRecipient, null, null, UUID.randomUUID().toString(), true)));

        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId, foreignRecipient), "general",
                        null, "Aviso", null, senderId, "CUSTOM", actor, null, null, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class)
                .verify();

        verify(inboxRepo, never()).save(any());
        verify(historyRepo, never()).save(any());
        verify(broadcastMsgRepo, org.mockito.Mockito.times(2)).save(any());
    }

    @Test
    void aSameSchoolRecipientOutsideTheSelectedGradeCannotReceiveTheBroadcast() {
        UUID student = UUID.randomUUID();
        when(enrollmentClient.getStudentsByGrade(org.mockito.ArgumentMatchers.eq(3),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(Mono.just(List.of(student)));
        when(userClient.getStudentGuardians(student)).thenReturn(Mono.just(List.of(UUID.randomUUID())));

        StepVerifier.create(broadcastService.sendBroadcast(List.of(parentId), "general", null, "Aviso", null,
                        senderId, "GRADE", actor, null, 3, null))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class).verify();

        verify(inboxRepo, never()).save(any());
    }

    @Test
    void shouldSendBroadcastToMultipleRecipients() {
        allowRecipients();
        List<UUID> recipients = List.of(parentId, UUID.randomUUID(), parentId);

        StepVerifier.create(broadcastService.sendBroadcast(
                        recipients, "comunicado", null, "Reunión mañana a las 8am", "urgente", senderId, "CUSTOM", actor, null, null, null))
                .assertNext(audit -> {
                    assertEquals("SENT", audit.getStatus());
                    assertEquals(2, audit.getRecipientCount());
                    assertEquals(senderId, audit.getSenderUserId());
                    assertEquals(actor.role(), audit.getSenderRole());
                    assertEquals("comunicado", audit.getNotificationType());
                })
                .verifyComplete();
    }

    @Test
    void shouldUseDefaultPriorityWhenNull() {
        allowRecipients();
        StepVerifier.create(broadcastService.sendBroadcast(
                        List.of(parentId), "general", null, "Aviso importante", null, senderId, "CUSTOM", actor, null, null, null))
                .assertNext(audit -> assertEquals("SENT", audit.getStatus()))
                .verifyComplete();
    }

    @Test
    void shouldSendPlainMessageWithoutRendering() {
        allowRecipients();
        String message = "Estimados padres, mañana no habrá clases. {esto es literal}";

        StepVerifier.create(broadcastService.sendBroadcast(
                        List.of(parentId), "comunicado", null, message, "normal", senderId, "CUSTOM", actor, null, null, null))
                .assertNext(audit -> assertEquals("SENT", audit.getStatus()))
                .verifyComplete();
    }

    @Test
    void shouldSaveTitleInInboxAndHistory() {
        allowRecipients();
        StepVerifier.create(broadcastService.sendBroadcast(
                        List.of(parentId), "evento", "Reunión de padres el lunes",
                        "La reunión es a las 8am en el aula 3.", "normal", senderId, "CUSTOM", actor, null, null, null))
                .assertNext(audit -> assertEquals("SENT", audit.getStatus()))
                .verifyComplete();

        ArgumentCaptor<NotificationInbox> mailbox = ArgumentCaptor.forClass(NotificationInbox.class);
        ArgumentCaptor<NotificationHistory> historyView = ArgumentCaptor.forClass(NotificationHistory.class);
        verify(inboxRepo).save(mailbox.capture());
        verify(historyRepo).save(historyView.capture());

        assertEquals("Reunión de padres el lunes", mailbox.getValue().getTitle());
        assertEquals("evento", mailbox.getValue().getNotificationType());
        assertEquals("La reunión es a las 8am en el aula 3.", mailbox.getValue().getBody());
        assertEquals("Reunión de padres el lunes", historyView.getValue().getTitle());
    }

    @Test
    void shouldUseTypeWhenTitleIsMissing() {
        allowRecipients();
        StepVerifier.create(broadcastService.sendBroadcast(
                        List.of(parentId), "evento", null, "Mensaje sin título", "normal", senderId, "CUSTOM", actor, null, null, null))
                .assertNext(audit -> assertEquals("SENT", audit.getStatus()))
                .verifyComplete();

        ArgumentCaptor<NotificationInbox> mailbox = ArgumentCaptor.forClass(NotificationInbox.class);
        verify(inboxRepo).save(mailbox.capture());

        assertEquals("evento", mailbox.getValue().getTitle());
    }

    @Test
    void shouldTrimTitleWhitespace() {
        assertEquals("evento", BroadcastService.normalizeTitle(null, "evento"));
        assertEquals("evento", BroadcastService.normalizeTitle("   ", "evento"));
        assertEquals("Reunión", BroadcastService.normalizeTitle("  Reunión  ", "evento"));
    }

    @Test
    void shouldExcludeParentsOfOtherSchoolsFromPeriodCloseRecipients() {
        UUID otherParent = UUID.randomUUID();
        when(userClient.getAllParents()).thenReturn(Mono.just(List.of(parentId, otherParent)));
        when(userClient.getUser(parentId)).thenReturn(Mono.just(
                new UserProfile(parentId, "Ana", "Pérez", schoolId.toString(), true)));
        when(userClient.getUser(otherParent)).thenReturn(Mono.just(
                new UserProfile(otherParent, "José", "Luna", UUID.randomUUID().toString(), true)));

        StepVerifier.create(broadcastService.getRecipients("all", null, null))
                .assertNext(ids -> assertEquals(List.of(parentId), ids))
                .verifyComplete();
    }

    @Test
    void globalAdminWithoutSchoolCanStillResolveAllParents() {
        BroadcastService global = new BroadcastService(inboxRepo, historyRepo, broadcastMsgRepo, new BroadcastAudienceService(userClient, enrollmentClient, academics, () -> Mono.just(java.util.Optional.empty()), new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors()), () -> Mono.just(java.util.Optional.empty()), new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors(), transactionManager());
        UUID otherParent = UUID.randomUUID();
        when(userClient.getAllParents()).thenReturn(Mono.just(List.of(parentId, otherParent)));

        StepVerifier.create(global.getRecipients("all", null, null))
                .expectNext(List.of(parentId, otherParent))
                .verifyComplete();
        org.mockito.Mockito.verify(userClient, org.mockito.Mockito.never()).getUser(any());
    }

    @Test
    void shouldResolveParentsByGrade() {
        when(enrollmentClient.getStudentsByGrade(1, 2026)).thenReturn(Mono.just(List.of(studentId)));
        when(userClient.getStudentGuardians(studentId)).thenReturn(Mono.just(List.of(parentId)));

        StepVerifier.create(broadcastService.getRecipients("grade", 1, null))
                .assertNext(ids -> {
                    assertEquals(1, ids.size());
                    assertEquals(parentId, ids.getFirst());
                })
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyWhenGradeIdMissingForGradeSegment() {
        StepVerifier.create(broadcastService.getRecipients("grade", null, null))
                .assertNext(ids -> assertEquals(0, ids.size()))
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyWhenSectionParamsMissing() {
        StepVerifier.create(broadcastService.getRecipients("section", null, null))
                .assertNext(ids -> assertEquals(0, ids.size()))
                .verifyComplete();
    }

    @Test
    void shouldDeduplicateParentsAcrossStudents() {
        UUID parentA = UUID.randomUUID();
        UUID studentA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();

        when(enrollmentClient.getStudentsBySection(1, 2, 2026))
                .thenReturn(Mono.just(List.of(studentA, studentB)));
        when(userClient.getStudentGuardians(studentA)).thenReturn(Mono.just(List.of(parentA)));
        when(userClient.getStudentGuardians(studentB)).thenReturn(Mono.just(List.of(parentA)));

        StepVerifier.create(broadcastService.getRecipients("section", 1, 2))
                .assertNext(ids -> {
                    assertEquals(1, ids.size(), "Should deduplicate shared parent");
                    assertEquals(parentA, ids.getFirst());
                })
                .verifyComplete();
    }
    @Test
    void aSectionFromAnotherGradeCannotReachEnrollmentOrDelivery() {
        when(academics.getCatalog(schoolId)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog(
                schoolId, List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicPeriod(2026, "Current period",
                        java.time.LocalDate.now().minusDays(10), java.time.LocalDate.now().plusDays(10), true)), List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicGrade(1, 2026, "Grade", true)),
                List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicSection(2, 9, "Foreign grade", true)))));
        StepVerifier.create(broadcastService.getRecipients("section", 1, 2))
                .expectError(BusinessException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(enrollmentClient, inboxRepo, historyRepo, userClient);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"grade", "section"})
    void expiredAcademicYearCannotResolveRecipients(String segment) {
        var today = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima"));
        when(academics.getCatalog(schoolId)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog(
                schoolId, List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicPeriod(77, "Expired", today.minusYears(2), today.minusYears(1), true)),
                List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicGrade(1, 77, "Grade", true)),
                List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicSection(2, 1, "A", true)))));
        StepVerifier.create(broadcastService.getRecipients(segment, 1, segment.equals("section") ? 2 : null))
                .expectError(BusinessException.class).verify();
        verifyNoInteractions(enrollmentClient, userClient, inboxRepo, historyRepo);
    }

    @Test
    void enrollmentReceivesTheCatalogPeriodIdInsteadOfTheCalendarYear() {
        var today = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima"));
        when(academics.getCatalog(schoolId)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog(
                schoolId, List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicPeriod(77, "Current", today.minusDays(1), today.plusDays(1), true)),
                List.of(new pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicGrade(1, 77, "Grade", true)), List.of())));
        when(enrollmentClient.getStudentsByGrade(1, 77)).thenReturn(Mono.just(List.of()));
        StepVerifier.create(broadcastService.getRecipients("grade", 1, null)).expectNext(List.of()).verifyComplete();
        org.mockito.Mockito.verify(enrollmentClient).getStudentsByGrade(1, 77);
    }

}
