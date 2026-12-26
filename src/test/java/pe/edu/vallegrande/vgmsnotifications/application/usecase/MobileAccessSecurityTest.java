package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.HmacMobileAccessProofClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class MobileAccessSecurityTest {
    private final UUID owner = UUID.randomUUID();
    private final MobileAccessRequestRepositoryPort requests = mock(MobileAccessRequestRepositoryPort.class);
    private final MobileDeviceRepositoryPort devices = mock(MobileDeviceRepositoryPort.class);
    private final MobileSessionRepositoryPort sessions = mock(MobileSessionRepositoryPort.class);
    private final MobileTokenClientPort tokens = mock(MobileTokenClientPort.class);
    private final HmacMobileAccessProofClientAdapter proofs = new HmacMobileAccessProofClientAdapter("x".repeat(32));
    private final MobileAccessService service;

    MobileAccessSecurityTest() throws Exception {
        service = new MobileAccessService(requests, devices, sessions, mock(UserClientPort.class), mock(ConversationRepositoryPort.class), new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.MobileCredentialsClientAdapter(tokens, mock(MobileTokenPolicyClientPort.class), proofs), new BusinessErrors());
    }

    private MobileAccess request() {
        var value = new MobileAccess(owner, "12345678", "912345678", "Test", "Parent", "installation", "Android", "android",
                LocalDateTime.now(ZoneId.of("America/Lima")).plusMinutes(5));
        value.approve(UUID.randomUUID());
        return value;
    }

    @Test
    void proofIsBoundToTheRequestOwnerAndInstallationAndRejectsTampering() {
        var request = request();
        String proof = proofs.issue(request.getId(), owner, request.getDeviceId());
        assertThat(proofs.matches(proof, request.getId(), owner, request.getDeviceId())).isTrue();
        assertThat(proofs.matches(proof, UUID.randomUUID(), owner, request.getDeviceId())).isFalse();
        assertThat(proofs.matches(proof, request.getId(), UUID.randomUUID(), request.getDeviceId())).isFalse();
        assertThat(proofs.matches(proof, request.getId(), owner, "another-installation")).isFalse();
        assertThat(proofs.matches(null, request.getId(), owner, request.getDeviceId())).isFalse();
        assertThat(proofs.matches("x".repeat(43), request.getId(), owner, request.getDeviceId())).isFalse();
    }

    @Test
    void knowingARequestIdDoesNotRevealStatusOrAllowRedemption() {
        var request = request();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        for (String proof : new String[]{"", proofs.issue(UUID.randomUUID(), owner, request.getDeviceId())}) {
            StepVerifier.create(service.getAccessStatus(request.getId(), proof)).expectError(AccessRequestException.class).verify();
            StepVerifier.create(service.enterAccess(request.getId(), proof)).expectError(AccessRequestException.class).verify();
        }
        verify(requests, never()).consumeApproved(any());
        verifyNoInteractions(devices, sessions, tokens);
    }

    @Test
    void approvedRequestCannotTakeOverAnotherParentsInstallation() {
        var request = request();
        var foreign = new MobileDevice(UUID.randomUUID(), "Other", request.getDeviceId(), "android", null);
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(true));
        when(devices.findByDeviceIdAndUserId(request.getDeviceId(), request.getUserId())).thenReturn(Mono.just(foreign));
        StepVerifier.create(service.enterAccess(request.getId(), proofs.issue(request.getId(), owner, request.getDeviceId())))
                .expectError(AccessRequestException.class).verify();
        verify(devices, never()).save(any());
        verifyNoInteractions(sessions, tokens);
    }

    @Test
    void anExistingForeignInstallationCannotBeRegisteredFromAnEmptyOwnerScopedRead() {
        var request = request();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(true));
        when(devices.findByDeviceIdAndUserId(request.getDeviceId(), owner)).thenReturn(Mono.empty());
        // El alta atómica encuentra el dispositivo ya ligado a otra cuenta.
        when(devices.registerIfAbsent(any())).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice(
                UUID.randomUUID(), "Otro", request.getDeviceId(), "android", null)));
        StepVerifier.create(service.enterAccess(request.getId(), proofs.issue(request.getId(), owner, request.getDeviceId())))
                .expectError(AccessRequestException.class).verify();
        verify(devices, never()).save(any());
        verifyNoInteractions(sessions, tokens);
    }

    @Test
    void consumedApprovalCannotCreateAnotherSession() {
        var request = request();
        when(requests.findById(request.getId())).thenReturn(Mono.just(request));
        when(requests.consumeApproved(request.getId())).thenReturn(Mono.just(false));
        StepVerifier.create(service.enterAccess(request.getId(), proofs.issue(request.getId(), owner, request.getDeviceId())))
                .expectError(AccessRequestException.class).verify();
        verifyNoInteractions(devices, sessions, tokens);
    }

    @Test
    void foreignDeviceRemovalDoesNotDeactivateItsSessions() {
        UUID device = UUID.randomUUID();
        when(devices.findByIdAndUserId(device, owner)).thenReturn(Mono.empty());
        StepVerifier.create(service.removeDevice(device, owner)).expectError().verify();
        verifyNoInteractions(sessions);
        verify(devices, never()).deleteByIdAndUserId(any(), any());
    }

    @Test
    void foreignSessionLogoutCannotCloseIt() {
        UUID session = UUID.randomUUID();
        when(sessions.findByIdAndUserId(session, owner)).thenReturn(Mono.empty());
        StepVerifier.create(service.logout(session, owner)).expectError().verify();
        verify(sessions, never()).save(any());
    }
}
