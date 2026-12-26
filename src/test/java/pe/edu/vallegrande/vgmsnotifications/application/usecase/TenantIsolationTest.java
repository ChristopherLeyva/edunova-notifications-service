package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationDeliveryService;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationConversationDelivery;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class TenantIsolationTest {
    private final NotificationInboxRepositoryPort inbox = mock(NotificationInboxRepositoryPort.class);
    private final NotificationResponseRepositoryPort responses = mock(NotificationResponseRepositoryPort.class);
    private final CallerClientPort caller = mock(CallerClientPort.class);
    private final TenantScopeClientPort noScope = () -> Mono.just(Optional.empty());
    private final BusinessErrors failures = new BusinessErrors();

    @Test
    void missingSchoolCannotListOrModifyAnInbox() {
        var service = new NotificationInboxService(inbox, failures, noScope, caller);
        UUID user = UUID.randomUUID();
        StepVerifier.create(service.getInbox(user, 20, 0)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.markAllRead(user)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.markRead(UUID.randomUUID(), user)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.countInbox(user)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(inbox);
    }

    @Test
    void missingSchoolCannotAcknowledgeRespondOrInspectAnAcknowledgment() {
        var service = new NotificationAcknowledgmentService(inbox, responses, failures, caller, noScope);
        UUID id = UUID.randomUUID(), user = UUID.randomUUID();
        StepVerifier.create(service.acknowledge(id, user)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.respond(id, user, "question", "Entendido")).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.isAcknowledged(id, user)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(inbox, responses);
    }

    @Test
    void knowingOwnNotificationIdDoesNotBypassTheSchoolBoundary() {
        UUID school = UUID.randomUUID(), user = UUID.randomUUID(), id = UUID.randomUUID();
        var notice = NotificationInbox.create(user, null, null);
        notice.setTenantId(UUID.randomUUID());
        when(inbox.findById(id)).thenReturn(Mono.just(notice));
        TenantScopeClientPort scope = () -> Mono.just(Optional.of(school));
        var service = new NotificationAcknowledgmentService(inbox, responses, failures, caller, scope);
        StepVerifier.create(service.acknowledge(id, user)).expectError(NotificationNotFoundException.class).verify();
        StepVerifier.create(service.respond(id, user, "question", "Entendido"))
                .expectError(NotificationNotFoundException.class).verify();
        StepVerifier.create(service.isAcknowledged(id, user)).expectError(NotificationNotFoundException.class).verify();
        verify(inbox, never()).save(any());
        verifyNoInteractions(responses);
    }

    @Test
    void successfulAcknowledgmentCarriesItsVerifiedSchool() {
        UUID school = UUID.randomUUID(), user = UUID.randomUUID(), id = UUID.randomUUID();
        var notice = NotificationInbox.create(user, null, null);
        notice.setTenantId(school);
        when(inbox.findById(id)).thenReturn(Mono.just(notice));
        when(inbox.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(responses.save(any())).thenAnswer(inv -> {
            NotificationReply response = inv.getArgument(0);
            assertThat(response.getTenantId()).isEqualTo(school);
            assertThat(response.getResponderUserId()).isEqualTo(user);
            return Mono.just(response);
        });
        var service = new NotificationAcknowledgmentService(inbox, responses, failures, caller,
                () -> Mono.just(Optional.of(school)));
        StepVerifier.create(service.acknowledge(id, user)).verifyComplete();
        verify(responses).save(any());
    }

    @Test
    void aDirectoryOutageDoesNotPersistAnUnscopedNotification() {
        var history = mock(NotificationHistoryRepositoryPort.class);
        var queue = mock(NotificationQueueRepositoryPort.class);
        var conversations = mock(ConversationRepositoryPort.class);
        var messages = mock(ConversationMessageRepositoryPort.class);
        var users = mock(UserClientPort.class);
        when(users.getUser(any())).thenReturn(Mono.error(new DependencyUnavailableException("Unavailable")));
        var service = new NotificationService(new NotificationDeliveryService(inbox, history, queue, users, mock(NotificationMetricsClientPort.class), failures, new NotificationConversationDelivery(conversations, messages, users)), history, failures, noScope, caller);
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(UUID.randomUUID(), "GATEWAY", null)));
        var request = new SendNotificationCommand();
        request.setRecipientId(UUID.randomUUID());
        request.setMessage("Aviso");
        request.setNotificationType("general");
        StepVerifier.create(service.send(request)).expectError(DependencyUnavailableException.class).verify();
        verifyNoInteractions(inbox, history, queue, conversations, messages);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER"})
    void anUnscopedManagerDoesNotFallBackToGlobalDashboardMetrics(String role) {
        var history = mock(NotificationHistoryRepositoryPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), role, null)));
        var service = new DashboardService(inbox, history, caller);
        StepVerifier.create(service.getDashboardMetrics()).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.getEngagementStats("week")).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        StepVerifier.create(service.getTrends("month")).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(inbox, history);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER"})
    void dashboardAndEngagementAlwaysQueryTheVerifiedSchoolEvenForAdmins(String role) {
        UUID school = UUID.randomUUID();
        var history = mock(NotificationHistoryRepositoryPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), role, school.toString())));
        when(inbox.countByTenantId(school)).thenReturn(Mono.just(10L));
        when(inbox.countUnreadByTenantId(school)).thenReturn(Mono.just(3L));
        when(history.countByTenantIdAndDateRange(eq(school), any(), any())).thenReturn(Mono.just(8L));
        when(inbox.countReadByTenantIdAndDateRange(eq(school), any(), any())).thenReturn(Mono.just(4L));
        var service = new DashboardService(inbox, history, caller);
        StepVerifier.create(service.getDashboardMetrics()).assertNext(metrics -> {
            assertThat(metrics.tenantId()).isEqualTo(school);
            assertThat(metrics.totalInbox()).isEqualTo(10);
            assertThat(metrics.unreadCount()).isEqualTo(3);
            assertThat(metrics.sentThisWeek()).isEqualTo(8);
        }).verifyComplete();
        for (var result : java.util.List.of(service.getEngagementStats("week"), service.getTrends("month"))) {
            StepVerifier.create(result).assertNext(stats -> {
                assertThat(stats.tenantId()).isEqualTo(school);
                assertThat(stats.totalSent()).isEqualTo(8);
                assertThat(stats.totalRead()).isEqualTo(4);
                assertThat(stats.readRate()).isEqualTo(50);
            }).verifyComplete();
        }
        verify(inbox).countByTenantId(school);
        verify(inbox).countUnreadByTenantId(school);
        verify(history, times(3)).countByTenantIdAndDateRange(eq(school), any(), any());
        verify(inbox, times(2)).countReadByTenantIdAndDateRange(eq(school), any(), any());
        verifyNoMoreInteractions(inbox, history);
    }

    @Test
    void missingIdentityInvalidSchoolAndNonManagerRolesCannotQueryTheDashboard() {
        var history = mock(NotificationHistoryRepositoryPort.class);
        var service = new DashboardService(inbox, history, caller);
        when(caller.resolveWithTenant()).thenReturn(Mono.empty());
        StepVerifier.create(service.getDashboardMetrics()).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), "ADMIN", "invalid-school")));
        StepVerifier.create(service.getEngagementStats("week")).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), "PARENT", UUID.randomUUID().toString())));
        StepVerifier.create(service.getDashboardMetrics()).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(inbox, history);
    }
}
