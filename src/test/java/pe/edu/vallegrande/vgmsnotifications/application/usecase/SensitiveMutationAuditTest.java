package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.util.UUID;
import java.util.stream.Stream;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import org.slf4j.LoggerFactory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class SensitiveMutationAuditTest {
    static Stream<Arguments> mobileCases() {
        return Stream.of("LOGOUT", "CLOSE_SESSION", "UPDATE_DEVICE", "REMOVE_DEVICE")
                .flatMap(action -> Stream.of("SUCCESS", "FAILED", "CANCELLED").map(outcome -> Arguments.of(action, outcome)));
    }
    static Stream<Arguments> replyCases() {
        return Stream.of("ACKNOWLEDGE", "RESPOND")
                .flatMap(action -> Stream.of("SUCCESS", "FAILED", "CANCELLED").map(outcome -> Arguments.of(action, outcome)));
    }
    private <T> Mono<T> result(T value, String outcome) {
        return switch (outcome) {
            case "FAILED" -> Mono.error(new IllegalStateException("private-error"));
            case "CANCELLED" -> Mono.never();
            default -> Mono.just(value);
        };
    }
    private void verifyAudit(Class<?> type, Mono<Void> operation, String action, String outcome, UUID actor, UUID resource) {
        var logger = (Logger) LoggerFactory.getLogger(type);
        var appender = new ListAppender<ILoggingEvent>(); appender.start(); logger.addAppender(appender);
        UUID tenant = UUID.randomUUID();
        try {
            var verifier = StepVerifier.create(operation.contextWrite(context -> context.put(TenantScopeClientPort.CONTEXT_KEY, tenant)));
            switch (outcome) {
                case "FAILED" -> verifier.expectError(IllegalStateException.class).verify();
                case "CANCELLED" -> verifier.thenAwait(java.time.Duration.ofMillis(10)).thenCancel().verify();
                default -> verifier.verifyComplete();
            }
            assertThat(appender.list).filteredOn(entry -> entry.getFormattedMessage().contains("Mutation audit"))
                    .singleElement().satisfies(entry -> assertThat(entry.getFormattedMessage())
                            .contains("at=", "action=" + action, "actor=" + actor, "tenant=" + tenant,
                                    "resource=" + resource, "outcome=" + outcome)
                            .doesNotContain("private-error", "private-payload"));
        } finally { logger.detachAppender(appender); appender.stop(); }
    }

    @ParameterizedTest @MethodSource("mobileCases")
    void mobileMutationsRecordEffectiveOutcomes(String action, String outcome) throws Exception {
        UUID actor = UUID.randomUUID(), resource = UUID.randomUUID();
        var devices = mock(MobileDeviceRepositoryPort.class);
        var sessions = mock(MobileSessionRepositoryPort.class);
        var service = new MobileAccessService(mock(MobileAccessRequestRepositoryPort.class), devices, sessions, mock(UserClientPort.class), mock(ConversationRepositoryPort.class), new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.MobileCredentialsClientAdapter(mock(MobileTokenClientPort.class), mock(MobileTokenPolicyClientPort.class), mock(MobileAccessProofClientPort.class)), new BusinessErrors());
        Mono<Void> operation;
        if (action.equals("LOGOUT") || action.equals("CLOSE_SESSION")) {
            var session = new MobileSession();
            when(sessions.findByIdAndUserId(resource, actor)).thenReturn(result(session, outcome));
            when(sessions.save(session)).thenReturn(Mono.just(session));
            operation = action.equals("LOGOUT") ? service.logout(resource, actor) : service.closeSession(resource, actor);
        } else {
            var device = new MobileDevice(actor, "Android", "installation", "android", null);
            when(devices.findByIdAndUserId(resource, actor)).thenReturn(result(device, outcome));
            when(devices.save(any())).thenReturn(Mono.just(device));
            when(sessions.deactivateByDeviceIdAndUserId(resource, actor)).thenReturn(Mono.empty());
            when(devices.deleteByIdAndUserId(resource, actor)).thenReturn(Mono.empty());
            operation = action.equals("UPDATE_DEVICE") ? service.updateDevice(resource, actor, "Android", false)
                    : service.removeDevice(resource, actor);
        }
        verifyAudit(MobileAccessService.class, operation, action, outcome, actor, resource);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"SUCCESS", "FAILED", "CANCELLED"})
    void deviceRegistrationIsAuditedAcrossAllOutcomes(String outcome) throws Exception {
        UUID actor = UUID.randomUUID();
        var request = new MobileAccess(actor, "12345678", "912345678", "Test", "Parent", "installation", "Android", "android",
                java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(5));
        request.approve(UUID.randomUUID());
        var requests = mock(MobileAccessRequestRepositoryPort.class);
        var devices = mock(MobileDeviceRepositoryPort.class);
        var sessions = mock(MobileSessionRepositoryPort.class);
        var tokens = mock(MobileTokenClientPort.class);
        var proofs = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.HmacMobileAccessProofClientAdapter("x".repeat(32));
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(true));
        var device = new MobileDevice(actor, "Android", "installation", "android", null);
        when(devices.findByDeviceIdAndUserId("installation", actor)).thenReturn(result(device, outcome));
        when(devices.save(device)).thenReturn(Mono.just(device));
        when(sessions.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(tokens.issue(any(), any(), any(), any(), any(), any())).thenReturn(Mono.just("issued"));
        var service = new MobileAccessService(requests, devices, sessions, mock(UserClientPort.class), mock(ConversationRepositoryPort.class), new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.MobileCredentialsClientAdapter(tokens, mock(MobileTokenPolicyClientPort.class), proofs), new BusinessErrors());
        verifyAudit(MobileAccessService.class, service.enterAccess(request.getId(),
                proofs.issue(request.getId(), actor, "installation")).then(), "REGISTER_DEVICE", outcome, actor, actor);
    }

    @ParameterizedTest @MethodSource("replyCases")
    void acknowledgmentAndReplyRecordEffectiveOutcomes(String action, String outcome) {
        UUID actor = UUID.randomUUID(), resource = UUID.randomUUID(), tenant = UUID.randomUUID();
        var inbox = NotificationInbox.create(actor, null, null); inbox.setTenantId(tenant); var inboxes = mock(NotificationInboxRepositoryPort.class);
        var replies = mock(NotificationResponseRepositoryPort.class);
        var scope = mock(TenantScopeClientPort.class);
        when(scope.requireTenantId()).thenReturn(Mono.just(tenant));
        when(inboxes.findById(resource)).thenReturn(Mono.just(inbox));
        when(inboxes.save(inbox)).thenReturn(Mono.just(inbox));
        when(replies.existsByTenantIdAndNotificationIdAndResponderUserId(tenant, resource, actor)).thenReturn(Mono.just(false));
        when(replies.save(any())).thenAnswer(invocation -> result(invocation.getArgument(0), outcome));
        var service = new NotificationAcknowledgmentService(inboxes, replies, new BusinessErrors(), mock(CallerClientPort.class), scope);
        verifyAudit(NotificationAcknowledgmentService.class,
                action.equals("ACKNOWLEDGE") ? service.acknowledge(resource, actor) : service.respond(resource, actor, "question", "private-payload"),
                action, outcome, actor, resource);
    }
}
