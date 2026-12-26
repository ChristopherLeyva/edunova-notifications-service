package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationDeliveryService;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationConversationDelivery;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import org.junit.jupiter.api.BeforeEach;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import static org.mockito.ArgumentMatchers.anyInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Envío de notificaciones (NotificationService)")
class NotificationServiceTest {

    @Mock
    private NotificationInboxRepositoryPort inboxRepo;
    @Mock
    private NotificationHistoryRepositoryPort historyRepo;
    @Mock
    private NotificationQueueRepositoryPort queueRepo;
    @Mock
    private ConversationRepositoryPort conversationRepo;

    @Mock
    private ConversationMessageRepositoryPort messageRepo;

    @Mock
    private UserClientPort userServiceClient;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort metrics =
            mock(pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort.class);
    private NotificationService sendService;
    private CallerClientPort caller;

    @Captor
    private ArgumentCaptor<NotificationInbox> inboxCaptor;
    @Captor
    private ArgumentCaptor<NotificationHistory> historyCaptor;
    @Captor
    private ArgumentCaptor<NotificationQueue> queueCaptor;

    private final UUID userId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final SendNotificationCommand validRequest = createValidRequest();

    @BeforeEach
    void setUp() {
        caller = org.mockito.Mockito.mock(CallerClientPort.class);
        org.mockito.Mockito.lenient().when(caller.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(userId, "DIRECTOR", tenantId.toString())));
        sendService = new NotificationService(new NotificationDeliveryService(inboxRepo, historyRepo, queueRepo, userServiceClient, metrics, new BusinessErrors(), new NotificationConversationDelivery(conversationRepo, messageRepo, userServiceClient)), historyRepo, new BusinessErrors(), () -> Mono.just(java.util.Optional.of(tenantId)), caller);
        // Tests use a verified school supplied through the outbound scope port.
        when(userServiceClient.getUser(any(UUID.class)))
                .thenReturn(Mono.just(new UserProfile(null, null, null, null, false)));
        org.mockito.Mockito.lenient().when(userServiceClient.getUserForAuthorization(userId))
                .thenReturn(Mono.just(new UserProfile(userId, "Parent", "Test", tenantId.toString(), true)));
        when(conversationRepo.findDirectBetween(any(UUID.class), any(UUID.class)))
                .thenReturn(Mono.empty());
        when(conversationRepo.findDirectBetween(any(UUID.class), any(UUID.class), any(UUID.class)))
                .thenReturn(Mono.empty());
        when(conversationRepo.findById(any(UUID.class))).thenReturn(Mono.empty());
        when(conversationRepo.findByIdForUpdate(any(UUID.class)))
                .thenAnswer(invocation -> conversationRepo.findById(invocation.getArgument(0)));
        when(conversationRepo.refreshMessageSummary(any(UUID.class), any(UUID.class))).thenReturn(Mono.empty());
        when(conversationRepo.save(any())).thenAnswer(inv -> {
            Conversation c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return Mono.just(c);
        });
        when(inboxRepo.save(any())).thenAnswer(inv -> {
            NotificationInbox saved = inv.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            return Mono.just(saved);
        });
        when(historyRepo.save(any())).thenAnswer(inv -> {
            NotificationHistory saved = inv.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            return Mono.just(saved);
        });
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "el rol {0} envía un aviso válido")
    @org.junit.jupiter.params.provider.ValueSource(strings = {"DIRECTOR", "TEACHER"})
    @DisplayName("envía un aviso válido y lo guarda en bandeja e historial")
    void shouldSendSuccessfully(String role) {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(userId, role, tenantId.toString())));
        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> {
                    assertEquals("SENT", response.getStatus());
                    assertNotNull(response.getNotificationId());
                })
                .verifyComplete();

        verify(inboxRepo).save(inboxCaptor.capture());
        assertEquals(userId, inboxCaptor.getValue().getRecipientUserId());
        assertEquals("falta", inboxCaptor.getValue().getNotificationType());
        assertEquals("Su hijo Juan ha falta hoy", inboxCaptor.getValue().getBody());
        assertEquals("web", inboxCaptor.getValue().getChannel());
        assertNotNull(inboxCaptor.getValue().getConversationId());

        verify(historyRepo).save(historyCaptor.capture());
        assertEquals(userId, historyCaptor.getValue().getRecipientId());
        assertEquals("falta", historyCaptor.getValue().getNotificationType());
        assertEquals(inboxCaptor.getValue().getId(), historyCaptor.getValue().getId(),
                "El historial debe consultar los acuses de la misma notificación de bandeja");
    }

    @Test
    @DisplayName("un reintento con la misma clave devuelve el aviso existente sin duplicarlo")
    void shouldReturnExistingWhenIdempotencyKeyMatches() {
        SendNotificationCommand request = createValidRequest();
        request.setIdempotencyKey("dup-key-123");

        NotificationInbox existing = NotificationInbox.create(userId, null, null);
        existing.setId(UUID.randomUUID());
        existing.setSenderUserId(userId);
        existing.setTenantId(tenantId);
        existing.setNotificationType("falta");

        when(inboxRepo.lockDeliveryKey(tenantId, "send:dup-key-123")).thenReturn(Mono.empty());
        when(inboxRepo.findByIdempotencyKey("dup-key-123")).thenReturn(Mono.just(existing));

        StepVerifier.create(sendService.send(request))
                .assertNext(response -> {
                    assertEquals(existing.getId(), response.getNotificationId());
                    assertEquals("SENT", response.getStatus());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("rechaza un aviso con mensaje vacío")
    void shouldRejectBlankMessage() {
        SendNotificationCommand request = createValidRequest();
        request.setMessage("   ");

        StepVerifier.create(sendService.send(request))
                .expectError(InvalidNotificationException.class)
                .verify();
    }

    @Test
    @DisplayName("el canal externo encola el aviso para su envío")
    void shouldQueueExternalChannel() {
        SendNotificationCommand request = createValidRequest();
        request.setChannel("externo");
        when(queueRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(sendService.send(request))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("externo", queueCaptor.getValue().getChannel());
        assertEquals(userId, queueCaptor.getValue().getRecipientId());
        assertEquals("falta", queueCaptor.getValue().getNotificationType());
    }

    @Test
    @DisplayName("el canal web no usa la cola externa")
    void shouldNotQueueWebChannel() {
        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(queueRepo, never()).save(any());
    }

    @Test
    void shouldQueueCombinedChannel() {
        SendNotificationCommand request = createValidRequest();
        request.setChannel("ambos");
        when(queueRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(sendService.send(request))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("ambos", queueCaptor.getValue().getChannel());
    }

    @Test
    void shouldReuseExistingDirectConversation() {
        Conversation existing = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        existing.setId(UUID.randomUUID());
        when(conversationRepo.findDirectBetween(any(UUID.class), any(UUID.class), any(UUID.class)))
                .thenReturn(Mono.just(existing));

        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(inboxRepo).save(inboxCaptor.capture());
        assertEquals(existing.getId(), inboxCaptor.getValue().getConversationId());
        verify(conversationRepo, never()).save(any());
    }

    @Test
    void shouldGetHistoryPaginated() {
        NotificationHistory h1 = new NotificationHistory();
        h1.setId(UUID.randomUUID());
        h1.setRecipientId(userId);
        h1.setSenderUserId(userId);
        h1.setChannel("web");
        h1.setNotificationType("falta");
        h1.setTitle("falta");
        h1.setBody("Falta registrada");
        h1.markSent(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        NotificationHistory h2 = new NotificationHistory();
        h2.setId(UUID.randomUUID());
        h2.setRecipientId(userId);
        h2.setSenderUserId(userId);
        h2.setChannel("web");
        h2.setNotificationType("tardanza");
        h2.setTitle("tardanza");
        h2.setBody("Tardanza registrada");
        h2.markSent(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        when(historyRepo.findByTenantIdAndRecipientIdPaginated(tenantId, userId, 0, 20))
                .thenReturn(Flux.just(h1, h2));
        when(historyRepo.countByTenantIdAndRecipientId(tenantId, userId)).thenReturn(Mono.just(2L));

        StepVerifier.create(sendService.getHistory(userId, 0, 20))
                .assertNext(response -> {
                    assertEquals(0, response.getNumber());
                    assertEquals(20, response.getSize());
                    assertEquals(2L, response.getTotalElements());
                    assertEquals(2, response.getContent().size());
                    assertEquals("falta", response.getContent().get(0).getNotificationType());
                    assertEquals("tardanza", response.getContent().get(1).getNotificationType());
                })
                .verifyComplete();
    }

    @Test
    void rejectsStudentFromAnotherInstitutionBeforeWritingAnything() {
        UUID child = UUID.randomUUID();
        var request = createValidRequest();
        request.setStudentId(child);
        when(userServiceClient.getUserForAuthorization(child)).thenReturn(Mono.just(
                new UserProfile(child, "Student", "Test", UUID.randomUUID().toString(), true)));
        when(userServiceClient.getUserForAuthorization(request.getRecipientId())).thenReturn(Mono.just(
                new UserProfile(request.getRecipientId(), "Parent", "Test", tenantId.toString(), true)));
        StepVerifier.create(sendService.send(request)).expectError(RuntimeException.class).verify();
        verify(inboxRepo, never()).save(any());
        verify(historyRepo, never()).save(any());
    }

    @Test
    void rejectsUnrelatedRecipientBeforeWritingAnything() {
        UUID child = UUID.randomUUID();
        var request = createValidRequest();
        request.setStudentId(child);
        when(userServiceClient.getUserForAuthorization(child)).thenReturn(Mono.just(
                new UserProfile(child, "Student", "Test", tenantId.toString(), true)));
        when(userServiceClient.getUserForAuthorization(request.getRecipientId())).thenReturn(Mono.just(
                new UserProfile(request.getRecipientId(), "Parent", "Test", tenantId.toString(), true)));
        when(userServiceClient.getStudentGuardians(child)).thenReturn(Mono.just(java.util.List.of(UUID.randomUUID())));
        StepVerifier.create(sendService.send(request)).expectError(RuntimeException.class).verify();
        verify(inboxRepo, never()).save(any());
        verify(historyRepo, never()).save(any());
    }

    private SendNotificationCommand createValidRequest() {
        SendNotificationCommand r = new SendNotificationCommand();
        r.setRecipientId(userId);
        r.setSenderUserId(userId);
        r.setChannel("web");
        r.setNotificationType("falta");
        r.setMessage("Su hijo Juan ha falta hoy");
        r.setPriority("normal");
        return r;
    }

    @Test
    @DisplayName("un rol gestor sin sede no obtiene el historial global")
    void managerWithoutTenantCannotReadGlobalHistory() {
        // Regresión: una sede nula no debe interpretarse como ADMIN ni devolver el historial global.
        StepVerifier.create(sendService.getAllHistory(0, 10, null, "DIRECTOR"))
                .expectError(BusinessException.class)
                .verify();
        verify(historyRepo, never()).findAllTenantsForGlobalAdmin(anyInt(), anyInt());
    }

    @Test
    @DisplayName("ADMIN sin sede si ve todas las sedes")
    void adminWithoutTenantCanReadGlobalHistory() {
        when(historyRepo.findAllTenantsForGlobalAdmin(0, 10)).thenReturn(Flux.empty());
        when(historyRepo.countAllTenantsForGlobalAdmin()).thenReturn(Mono.just(0L));

        StepVerifier.create(sendService.getAllHistory(0, 10, null, "ADMIN"))
                .expectNextCount(1).verifyComplete();
    }

    @Test
    @DisplayName("un director con sede solo ve los avisos de su sede")
    void directorCanReadOnlyOwnSchoolHistory() {
        var schoolId = java.util.UUID.randomUUID();
        when(historyRepo.findByTenantIdPaginated(schoolId, 0, 10)).thenReturn(Flux.empty());
        when(historyRepo.countByTenantId(schoolId)).thenReturn(Mono.just(0L));

        StepVerifier.create(sendService.getAllHistory(0, 10, schoolId, "DIRECTOR"))
                .expectNextCount(1).verifyComplete();
        verify(historyRepo, never()).findAllTenantsForGlobalAdmin(anyInt(), anyInt());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER"})
    void restHistoryOverloadUsesContextTenantAndNeverFallsBackToGlobal(String role) {
        UUID tenant = UUID.randomUUID();
        var scoped = new NotificationService(new NotificationDeliveryService(inboxRepo, historyRepo, queueRepo, userServiceClient, metrics, new BusinessErrors(), new NotificationConversationDelivery(conversationRepo, messageRepo, userServiceClient)), historyRepo, new BusinessErrors(), () -> Mono.just(java.util.Optional.of(tenant)), caller);
        when(historyRepo.findByTenantIdPaginated(tenant, 0, 10)).thenReturn(Flux.empty());
        when(historyRepo.countByTenantId(tenant)).thenReturn(Mono.just(0L));
        StepVerifier.create(scoped.getAllHistory(0, 10, role)).expectNextCount(1).verifyComplete();
        verify(historyRepo).findByTenantIdPaginated(tenant, 0, 10);
        verify(historyRepo).countByTenantId(tenant);
        verify(historyRepo, never()).findAllTenantsForGlobalAdmin(anyInt(), anyInt());
        verify(historyRepo, never()).countAllTenantsForGlobalAdmin();
        org.mockito.Mockito.verifyNoMoreInteractions(historyRepo);
        org.mockito.Mockito.clearInvocations(historyRepo);
        var unscoped = new NotificationService(new NotificationDeliveryService(inboxRepo, historyRepo, queueRepo, userServiceClient, metrics, new BusinessErrors(), new NotificationConversationDelivery(conversationRepo, messageRepo, userServiceClient)), historyRepo, new BusinessErrors(), () -> Mono.just(java.util.Optional.empty()), caller);
        StepVerifier.create(unscoped.getAllHistory(0, 10, role)).expectError(BusinessException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(historyRepo);
    }

}
