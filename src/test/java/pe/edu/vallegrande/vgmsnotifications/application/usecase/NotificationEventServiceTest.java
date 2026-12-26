package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPayloadClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationEventServiceTest {

    private final UUID school = UUID.randomUUID();
    private final UUID person = UUID.randomUUID();

    @Mock private NotificationEventRepositoryPort events;
    @Mock private EventPayloadClientPort payloads;
    @Mock private TenantScopeClientPort tenantScope;
    @Mock private CallerClientPort caller;
    @Mock private pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPublisherClientPort publisher;

    private NotificationEventService service;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(publisher.requirePublisher(any(), any())).thenReturn(Mono.empty());
        service = new NotificationEventService(events, payloads, tenantScope, caller, publisher);
    }

    @Test
    void untrustedPublisherIsRejectedBeforePersistenceEvenWhenTheUseCaseIsCalledDirectly() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.just(school));
        when(payloads.toJson(any())).thenReturn("{}");
        when(publisher.requirePublisher("attendance", school)).thenReturn(Mono.error(
                new BusinessException(FailureReason.ACCESS_DENIED, "Not authorized")));
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person)))
                .expectError(BusinessException.class).verify();
        verify(events, never()).save(any());
    }

    @Test
    void ingestionPersistsSerializedEventOnlyWithinResolvedSchool() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.just(school));
        when(payloads.toJson(Map.of("studentId", person.toString()))).thenReturn("{\"studentId\":\"" + person + "\"}");
        when(events.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person)))
                .verifyComplete();
        var saved = org.mockito.ArgumentCaptor.forClass(NotificationEvent.class);
        verify(events).save(saved.capture());
        assertThat(saved.getValue().getTenantId()).isEqualTo(school);
        assertThat(saved.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(saved.getValue().getPayload()).isEqualTo("{\"studentId\":\"" + person + "\"}");
    }

    @Test
    void ingestionDoesNotPersistIfTenantCannotBeResolved() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Sin sede")));
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person)))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verify(events, never()).save(any());
    }

    @Test
    void malformedEventInputsAreRejectedBeforeAuthorizationOrPersistence() {
        for (String invalid : new String[]{null, "", " ", "x".repeat(51), "event/type"}) {
            StepVerifier.create(service.ingestEvent(invalid, "attendance", pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person)))
                    .expectErrorMatches(error -> error instanceof BusinessException business
                            && business.reason() == FailureReason.INVALID_INPUT).verify();
        }
        for (String invalid : new String[]{null, "", " ", "x".repeat(31), "Attendance", "source/service"}) {
            StepVerifier.create(service.ingestEvent("ABSENCE", invalid, pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person)))
                    .expectError(BusinessException.class).verify();
        }
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", null))
                .expectError(BusinessException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(events, payloads, tenantScope, caller, publisher);
    }

    @Test
    void processingMarksAnEventProcessed() {
        NotificationEvent event = new NotificationEvent();
        event.setId(UUID.randomUUID()); event.setTenantId(UUID.randomUUID());
        event.setEventType("ABSENCE");
        when(events.save(event)).thenReturn(Mono.just(event));
        StepVerifier.create(service.processEvent(event)).verifyComplete();
        assertThat(event.getStatus()).isEqualTo("PROCESSED");
        assertThat(event.getProcessedAt()).isNotNull();
    }

    @Test
    void globalAdminSeesAllEventsButSchoolManagerOnlySeesTheirSchool() {
        NotificationEvent own = new NotificationEvent();
        own.setTenantId(school);
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(person, "ADMIN", null)));
        when(events.findAllTenantsForGlobalAdmin()).thenReturn(Flux.just(own));
        StepVerifier.create(service.listAuthorizedEvents()).expectNext(own).verifyComplete();

        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(person, "DIRECTOR", school.toString())));
        when(events.findAllByTenantId(school)).thenReturn(Flux.just(own));
        StepVerifier.create(service.listAuthorizedEvents()).expectNext(own).verifyComplete();
        verify(events).findAllByTenantId(school);
    }

    @Test
    void parentsAndManagersWithoutSchoolCannotListEvents() {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(person, "PARENT", school.toString())));
        StepVerifier.create(service.listAuthorizedEvents()).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(person, "DIRECTOR", null)));
        StepVerifier.create(service.listAuthorizedEvents()).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verify(events, never()).findAllTenantsForGlobalAdmin();
    }
    @Test
    void aForeignPayloadTenantIsRejectedBeforeAuthorizationAndPersistence() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.just(school));
        UUID foreign = UUID.randomUUID();
        for (pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload payload : java.util.List.of(
                new pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload(person, null, null, null, null, null, null, null, null, foreign, null, null),
                new pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload(person, null, null, null, null, null, null, null, null, null, foreign, null),
                new pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload(person, null, null, null, null, null, null, null, null, null, null, foreign))) {
            StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", payload))
                    .expectErrorMatches(error -> error instanceof BusinessException business
                            && business.reason() == FailureReason.ACCESS_DENIED).verify();
        }
        org.mockito.Mockito.verifyNoInteractions(events, payloads, publisher);
    }

    @Test
    void unauthenticatedCallersCannotUseTheGlobalEventList() {
        when(caller.requireAuthenticated()).thenReturn(Mono.error(
                new BusinessException(FailureReason.UNAUTHENTICATED, "Authentication required")));
        StepVerifier.create(service.listAuthorizedEvents()).expectError(BusinessException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(events);
    }
    @Test
    void explicitOperationKeysArePreservedAndUnkeyedIdenticalEventsRemainDistinct() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.just(school));
        when(payloads.toJson(any())).thenReturn("{}");
        when(events.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload payload = pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(person);
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", payload, "operation-1")).verifyComplete();
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", payload)).verifyComplete();
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", payload)).verifyComplete();
        var saved = org.mockito.ArgumentCaptor.forClass(NotificationEvent.class);
        verify(events, org.mockito.Mockito.times(3)).save(saved.capture());
        var values = saved.getAllValues();
        assertThat(values.get(0).getIngestionKey()).isEqualTo("attendance:operation-1");
        assertThat(values.get(1).getIngestionKey()).isNotEqualTo(values.get(2).getIngestionKey());
    }

    @Test
    void malformedPayloadCannotReachThePublisherOrPersistence() {
        when(tenantScope.requireTenantId()).thenReturn(Mono.just(school));
        StepVerifier.create(service.ingestEvent("ABSENCE", "attendance", pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.forStudent(new UUID(0, 0))))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.INVALID_INPUT).verify();
        org.mockito.Mockito.verifyNoInteractions(events, payloads, publisher);
    }

}
