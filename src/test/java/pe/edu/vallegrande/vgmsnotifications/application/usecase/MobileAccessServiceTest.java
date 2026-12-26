package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessRequestRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileDeviceRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenPolicyClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MobileAccessServiceTest {

    private final UUID parent = UUID.randomUUID();
    private final UUID admin = UUID.randomUUID();
    private final UUID school = UUID.randomUUID();

    @Mock private MobileAccessRequestRepositoryPort requests;
    @Mock private MobileDeviceRepositoryPort devices;
    @Mock private MobileSessionRepositoryPort sessions;
    @Mock private UserClientPort users;
    @Mock private ConversationRepositoryPort conversations;
    @Mock private MobileTokenClientPort tokens;
    @Mock private MobileTokenPolicyClientPort policy;

    private MobileAccessService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new MobileAccessService(requests, devices, sessions, users, conversations, new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.MobileCredentialsClientAdapter(tokens, policy, new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.HmacMobileAccessProofClientAdapter("x".repeat(32))), new BusinessErrors());
    }

    private String proof(MobileAccess request) {
        return new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.HmacMobileAccessProofClientAdapter("x".repeat(32))
                .issue(request.getId(), request.getUserId(), request.getDeviceId());
    }

    private MobileAccess pendingRequest() {
        return new MobileAccess(parent, "12345678", "999999999", "Ana", "Pérez",
                "phone-1", "Pixel", "android", LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(15));
    }

    private UserProfile verifiedParent() {
        return new UserProfile(parent, "Ana", "Pérez", school.toString(), true);
    }

    @Test
    void accountSessionRevocationWorksAcrossInstitutionSelections() {
        UUID sessionId = UUID.randomUUID();
        var session = new MobileSession(parent, UUID.randomUUID(), "refresh-fixture",
                LocalDateTime.now().plusDays(1), null, null);
        session.setId(sessionId);
        when(sessions.findByIdAndUserId(sessionId, parent)).thenReturn(Mono.just(session));
        when(sessions.save(session)).thenReturn(Mono.just(session));
        for (UUID tenant : java.util.List.of(school, UUID.randomUUID())) {
            StepVerifier.create(service.closeSession(sessionId, parent).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort.CONTEXT_KEY, tenant)))
                    .verifyComplete();
        }
        verify(sessions, org.mockito.Mockito.times(2)).findByIdAndUserId(sessionId, parent);
        org.junit.jupiter.api.Assertions.assertFalse(session.isActive());
    }

    @Test
    void globalDeviceRevocationDoesNotDependOnSelectedInstitution() {
        UUID deviceId = UUID.randomUUID();
        var device = new MobileDevice(parent, "Phone", "installation", "android", null);
        device.setId(deviceId);
        when(devices.findByIdAndUserId(deviceId, parent)).thenReturn(Mono.just(device));
        when(sessions.deactivateByDeviceIdAndUserId(deviceId, parent)).thenReturn(Mono.empty());
        when(devices.deleteByIdAndUserId(deviceId, parent)).thenReturn(Mono.empty());
        for (UUID tenant : java.util.List.of(school, UUID.randomUUID())) {
            StepVerifier.create(service.removeDevice(deviceId, parent).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort.CONTEXT_KEY, tenant)))
                    .verifyComplete();
        }
        verify(sessions, org.mockito.Mockito.times(2)).deactivateByDeviceIdAndUserId(deviceId, parent);
        verify(devices, org.mockito.Mockito.times(2)).deleteByIdAndUserId(deviceId, parent);
    }

    @Test
    void anotherAccountCannotRevokeADeviceByChangingInstitution() {
        UUID deviceId = UUID.randomUUID(), otherUser = UUID.randomUUID();
        when(devices.findByIdAndUserId(deviceId, otherUser)).thenReturn(Mono.empty());
        StepVerifier.create(service.removeDevice(deviceId, otherUser).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort.CONTEXT_KEY, school)))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.DeviceNotRegisteredException.class).verify();
        verify(sessions, never()).deactivateByDeviceIdAndUserId(any(), any());
        verify(devices, never()).deleteByIdAndUserId(any(), any());
    }

    @Test
    void requestAccessExpiresOlderDeviceRequestsBeforeSavingTheVerifiedParent() {
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.just(verifiedParent()));
        when(policy.accessExpMinutes()).thenReturn(15L);
        when(requests.expirePendingByDeviceId("phone-1")).thenReturn(Mono.empty());
        when(requests.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.requestAccess("999999999", "12345678", "Pixel", "phone-1", "android"))
                .assertNext(request -> {
                    assertThat(request.getUserId()).isEqualTo(parent);
                    assertThat(request.getRequestProof()).hasSize(43);
                    assertThat(request.getStatus()).isEqualTo(MobileAccess.STATUS_PENDING);
                    assertThat(request.getDeviceId()).isEqualTo("phone-1");
                    assertThat(request.getInstitutionId()).isEqualTo(school);
                    assertThat(request.getExpiresAt()).isAfter(LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(14));
                }).verifyComplete();
        verify(requests).expirePendingByDeviceId("phone-1");
    }

    private MobileAccessService demoService() {
        var credentials = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.MobileCredentialsClientAdapter(tokens, policy,
                new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.HmacMobileAccessProofClientAdapter("x".repeat(32)));
        credentials.setDemoNationalId("70000001");
        credentials.setDemoPhone("900000001");
        return new MobileAccessService(requests, devices, sessions, users, conversations, credentials, new BusinessErrors());
    }

    @Test
    void demoModeAssignsUnknownCredentialsToTheDemoParentAndStoresItsData() {
        when(users.verifyParent("11112222", "988887777")).thenReturn(Mono.empty());
        when(users.verifyParent("70000001", "900000001")).thenReturn(Mono.just(verifiedParent()));
        when(policy.accessExpMinutes()).thenReturn(5L);
        when(requests.expirePendingByDeviceId("phone-1")).thenReturn(Mono.empty());
        when(requests.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(demoService().requestAccess("988887777", "11112222", "Pixel", "phone-1", "android"))
                .assertNext(request -> {
                    assertThat(request.getUserId()).isEqualTo(parent);
                    assertThat(request.getNationalId()).isEqualTo("70000001");
                    assertThat(request.getPhoneNumber()).isEqualTo("900000001");
                    assertThat(request.getStatus()).isEqualTo(MobileAccess.STATUS_PENDING);
                }).verifyComplete();
    }

    @Test
    void demoModeKeepsARegisteredParentAsTheRequester() {
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.just(verifiedParent()));
        when(policy.accessExpMinutes()).thenReturn(5L);
        when(requests.expirePendingByDeviceId("phone-1")).thenReturn(Mono.empty());
        when(requests.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(demoService().requestAccess("999999999", "12345678", "Pixel", "phone-1", "android"))
                .assertNext(request -> assertThat(request.getNationalId()).isEqualTo("12345678")).verifyComplete();
        verify(users, never()).verifyParent("70000001", "900000001");
    }

    @Test
    void requestAccessRejectsUnverifiedParentWithoutPersisting() {
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.empty());
        StepVerifier.create(service.requestAccess("999999999", "12345678", "Pixel", "phone-1", "android"))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("No registrado"))
                .verify();
        verify(requests, never()).save(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"inactive", "missing", "invalid", "zero"})
    void requestRejectsInactiveOrUnscopedParentContext(String state) {
        String tenant = switch (state) {
            case "missing" -> null;
            case "invalid" -> "not-a-tenant";
            case "zero" -> new UUID(0, 0).toString();
            default -> school.toString();
        };
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.just(
                new UserProfile(parent, "Ana", "Parent", tenant, !"inactive".equals(state))));
        StepVerifier.create(service.requestAccess("999999999", "12345678", "Pixel", "phone-1", "android"))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(requests);
    }

    @Test
    void approvingRequestCreatesDirectConversationScopedToTheParentsSchool() {
        MobileAccess request = pendingRequest();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.just(verifiedParent()));
        when(requests.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(conversations.findDirectBetween(school, admin, parent)).thenReturn(Mono.empty());
        when(conversations.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.approveAccessRequest(request.getId(), admin, null))
                .assertNext(approved -> {
                    assertThat(approved.getStatus()).isEqualTo(MobileAccess.STATUS_APPROVED);
                    assertThat(approved.getDecidedBy()).isEqualTo(admin);
                }).verifyComplete();
        ArgumentCaptor<Conversation> created = ArgumentCaptor.forClass(Conversation.class);
        verify(conversations).save(created.capture());
        assertThat(created.getValue().getTenantId()).isEqualTo(school);
        assertThat(created.getValue().getParticipants()).containsExactly(admin, parent);
        assertThat(created.getValue().getTitle()).contains("Ana Pérez");
    }

    @Test
    void approvalRejectsAParentWhoNoLongerMatchesTheRequest() {
        MobileAccess request = pendingRequest();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(users.verifyParent("12345678", "999999999"))
                .thenReturn(Mono.just(new UserProfile(UUID.randomUUID(), "Other", "Parent", school.toString(), true)));

        StepVerifier.create(service.approveAccessRequest(request.getId(), admin, null))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("No registrado"))
                .verify();
        verify(requests, never()).save(any());
        verify(conversations, never()).save(any());
    }

    @Test
    void expiredPendingRequestCannotBeUsedToIssueMobileTokens() {
        MobileAccess request = pendingRequest();
        request.setExpiresAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")).minusSeconds(1));
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));

        StepVerifier.create(service.getAccessStatus(request.getId(), proof(request)))
                .assertNext(expired -> assertThat(expired.getStatus()).isEqualTo(MobileAccess.STATUS_EXPIRED))
                .verifyComplete();
        verify(requests, never()).save(request);
        verify(tokens, never()).issue(any(), any(), any(), any(), any(), any());
    }

    @Test
    void approvedRequestCreatesDeviceSessionAndAccessToken() {
        MobileAccess request = pendingRequest();
        request.approve(admin);
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(true));
        when(devices.findByDeviceIdAndUserId(eq("phone-1"), any())).thenReturn(Mono.empty());
        when(devices.registerIfAbsent(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(sessions.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(policy.refreshTokenExpHours()).thenReturn(24L);
        when(policy.accessTokenExpMs()).thenReturn(60000L);
        when(tokens.issue(eq(parent), any(), any(), eq("Pixel"), any(Instant.class), any(Instant.class)))
                .thenReturn(Mono.just("signed-access-token"));

        StepVerifier.create(service.enterAccess(request.getId(), proof(request)))
                .assertNext(session -> {
                    assertThat(session.getAccessToken()).isEqualTo("signed-access-token");
                    assertThat(session.getRefreshToken()).isNotBlank();
                    assertThat(session.getExpiresIn()).isEqualTo(60L);
                }).verifyComplete();
        ArgumentCaptor<MobileSession> saved = ArgumentCaptor.forClass(MobileSession.class);
        verify(sessions).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(parent);
    }

    @Test
    void concurrentRegistrationOfTheSameDeviceReusesTheStoredOne() {
        MobileAccess request = pendingRequest();
        request.approve(admin);
        var stored = new MobileDevice(parent, "Pixel", "phone-1", "android", null);
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(true));
        when(devices.findByDeviceIdAndUserId(eq("phone-1"), any())).thenReturn(Mono.empty());
        // Otra petición ganó la carrera: el alta atómica devuelve el registro existente del mismo apoderado.
        when(devices.registerIfAbsent(any())).thenReturn(Mono.just(stored));
        when(sessions.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(policy.refreshTokenExpHours()).thenReturn(24L);
        when(policy.accessTokenExpMs()).thenReturn(60000L);
        when(tokens.issue(eq(parent), eq(stored.getId()), any(), eq("Pixel"), any(Instant.class), any(Instant.class)))
                .thenReturn(Mono.just("signed-access-token"));

        StepVerifier.create(service.enterAccess(request.getId(), proof(request)))
                .assertNext(session -> assertThat(session.getAccessToken()).isEqualTo("signed-access-token"))
                .verifyComplete();
        verify(devices, never()).save(any());
    }

    @Test
    void requestListingDefaultsToPendingButAcceptsExplicitStatus() {
        MobileAccess request = pendingRequest();
        when(requests.findByStatus("PENDING")).thenReturn(Flux.just(request));
        when(requests.findByStatus("APPROVED")).thenReturn(Flux.empty());

        StepVerifier.create(service.listAccessRequests(null, null)).expectNext(request).verifyComplete();
        StepVerifier.create(service.listAccessRequests("approved", null)).verifyComplete();
        verify(requests).findByStatus("PENDING");
        verify(requests).findByStatus("APPROVED");
    }

    @Test
    void directorListingIsScopedToTheirInstitution() {
        MobileAccess request = pendingRequest();
        request.setInstitutionId(school);
        when(requests.findByStatusAndInstitution("PENDING", school)).thenReturn(Flux.just(request));

        StepVerifier.create(service.listAccessRequests(null, school)).expectNext(request).verifyComplete();
        verify(requests, never()).findByStatus(any());
    }

    @Test
    void directorApprovesRequestFromTheirOwnInstitution() {
        UUID director = UUID.randomUUID();
        MobileAccess request = pendingRequest();
        request.setInstitutionId(school);
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(users.verifyParent("12345678", "999999999")).thenReturn(Mono.just(verifiedParent()));
        when(requests.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(conversations.findDirectBetween(school, director, parent)).thenReturn(Mono.empty());
        when(conversations.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.approveAccessRequest(request.getId(), director, school))
                .assertNext(approved -> {
                    assertThat(approved.getStatus()).isEqualTo(MobileAccess.STATUS_APPROVED);
                    assertThat(approved.getDecidedBy()).isEqualTo(director);
                }).verifyComplete();
    }

    @Test
    void directorCannotApproveOrRejectRequestFromAnotherInstitution() {
        UUID otherSchool = UUID.randomUUID();
        MobileAccess request = pendingRequest();
        request.setInstitutionId(school);
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));

        StepVerifier.create(service.approveAccessRequest(request.getId(), UUID.randomUUID(), otherSchool))
                .expectErrorSatisfies(e -> {
                    assertThat(e).hasMessageContaining("Solicitud no encontrada");
                    // 404 indistinguible de una solicitud inexistente: no revela datos de otra sede.
                    assertThat(e).isInstanceOf(pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException.class);
                })
                .verify();
        StepVerifier.create(service.rejectAccessRequest(request.getId(), UUID.randomUUID(), otherSchool))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("Solicitud no encontrada"))
                .verify();
        verify(requests, never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(users);
    }

    @Test
    void legacyRequestWithoutInstitutionIsOnlyVisibleToAdmin() {
        MobileAccess request = pendingRequest();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));

        StepVerifier.create(service.rejectAccessRequest(request.getId(), UUID.randomUUID(), school))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("Solicitud no encontrada"))
                .verify();
        verify(requests, never()).save(any());
    }

    @Test
    void refreshingRotatesCredentialsWithoutCreatingAnotherSession() {
        var device = new MobileDevice(parent, "Pixel", "phone-1", "android", null);
        var session = new MobileSession(parent, device.getId(), "current-refresh",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(1), null, null);
        session.setNew(false);
        UUID originalSessionId = session.getId();
        when(sessions.findByRefreshToken("current-refresh")).thenReturn(Mono.just(session));
        when(devices.findByIdAndUserId(device.getId(), parent)).thenReturn(Mono.just(device));
        when(sessions.save(session)).thenReturn(Mono.just(session));
        when(policy.refreshTokenExpHours()).thenReturn(24L);
        when(policy.accessTokenExpMs()).thenReturn(60000L);
        when(tokens.issue(eq(parent), eq(device.getId()), eq(originalSessionId), eq("Pixel"),
                any(Instant.class), any(Instant.class))).thenReturn(Mono.just("renewed-access"));

        StepVerifier.create(service.refreshToken("current-refresh"))
                .assertNext(result -> {
                    assertThat(result.getAccessToken()).isEqualTo("renewed-access");
                    assertThat(result.getRefreshToken()).isNotEqualTo("current-refresh");
                    assertThat(result.getRefreshToken()).isEqualTo(session.getRefreshToken());
                }).verifyComplete();
        assertThat(session.getId()).isEqualTo(originalSessionId);
        assertThat(session.isNew()).isFalse();
        assertThat(session.getExpiresAt()).isAfter(LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(23));
        verify(sessions).save(session);
    }

    @Test
    void missingDeviceCannotProduceAnEmptySuccessfulRefresh() {
        var session = new MobileSession(parent, UUID.randomUUID(), "refresh",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(1), null, null);
        when(sessions.findByRefreshToken("refresh")).thenReturn(Mono.just(session));
        when(devices.findByIdAndUserId(session.getDeviceId(), parent)).thenReturn(Mono.empty());

        StepVerifier.create(service.refreshToken("refresh"))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException.class)
                .verify();
        verify(sessions, never()).save(any());
        verify(tokens, never()).issue(any(), any(), any(), any(), any(), any());
    }

    @Test
    void closedSessionCannotBeRenewed() {
        var session = new MobileSession(parent, UUID.randomUUID(), "refresh",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(1), null, null);
        session.close();
        when(sessions.findByRefreshToken("refresh")).thenReturn(Mono.just(session));

        StepVerifier.create(service.refreshToken("refresh"))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException.class)
                .verify();
        verify(sessions, never()).save(any());
    }

    @Test
    void activeSessionListingExcludesExpiredSessions() {
        var expired = new MobileSession(parent, UUID.randomUUID(), "expired",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).minusMinutes(1), null, null);
        var active = new MobileSession(parent, UUID.randomUUID(), "active",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(1), null, null);
        when(sessions.findActiveByUserId(parent)).thenReturn(Flux.just(expired, active));

        StepVerifier.create(service.getActiveSessions(parent)).expectNext(active).verifyComplete();
    }
}
