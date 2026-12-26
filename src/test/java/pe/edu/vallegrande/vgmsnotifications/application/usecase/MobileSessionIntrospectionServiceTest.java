package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.VerifiedMobileCredential;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationContact;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class MobileSessionIntrospectionServiceTest {
    private final MobileCredentialVerifierClientPort credentials = mock(MobileCredentialVerifierClientPort.class);
    private final MobileSessionRepositoryPort sessions = mock(MobileSessionRepositoryPort.class);
    private final UserClientPort users = mock(UserClientPort.class);
    private final MobileSessionIntrospectionService service = new MobileSessionIntrospectionService(credentials, sessions, users);
    private final UUID user = UUID.randomUUID(), device = UUID.randomUUID(), tenant = UUID.randomUUID();
    private MobileSession session;
    private Instant expiry;

    @BeforeEach void setup() {
        session = new MobileSession(user, device, "unused", LocalDateTime.now(ZoneId.of("America/Lima")).plusHours(2), null, null);
        expiry = Instant.now().plusSeconds(300);
        when(credentials.verify("credential")).thenReturn(Mono.just(new VerifiedMobileCredential(
                user, session.getId(), device, Instant.now().minusSeconds(10), expiry)));
        when(sessions.findByIdAndUserId(session.getId(), user)).thenReturn(Mono.just(session));
        when(users.getConversationContact(user)).thenReturn(Mono.just(parent(true, "PARENT", tenant)));
    }
    private ConversationContact parent(boolean active, String role, UUID tenantId) {
        return new ConversationContact(user, null, null, role, null, tenantId, active);
    }
    @Test void verifiesCurrentIdentityAndBoundsExpiry() {
        StepVerifier.create(service.introspect("credential")).assertNext(identity -> {
            assertThat(identity.userId()).isEqualTo(user);
            assertThat(identity.tenantId()).isEqualTo(tenant);
            assertThat(identity.role()).isEqualTo("PARENT");
            assertThat(identity.expiresAt()).isEqualTo(expiry);
        }).verifyComplete();
    }
    @ParameterizedTest @ValueSource(strings = {"revoked", "expired", "wrong-user", "wrong-device", "missing"})
    void rejectsInvalidSession(String scenario) {
        switch (scenario) {
            case "revoked" -> session.close();
            case "expired" -> session.setExpiresAt(LocalDateTime.now(ZoneId.of("America/Lima")).minusSeconds(1));
            case "wrong-user" -> session.setUserId(UUID.randomUUID());
            case "wrong-device" -> session.setDeviceId(UUID.randomUUID());
            default -> when(sessions.findByIdAndUserId(session.getId(), user)).thenReturn(Mono.empty());
        }
        StepVerifier.create(service.introspect("credential")).expectError(SessionExpiredException.class).verify();
        verifyNoInteractions(users);
    }
    @ParameterizedTest @ValueSource(strings = {"inactive", "staff", "missing-tenant", "missing-profile"})
    void rejectsDisabledOrNonParentIdentity(String scenario) {
        when(users.getConversationContact(user)).thenReturn(scenario.equals("missing-profile") ? Mono.empty()
                : Mono.just(parent(!scenario.equals("inactive"), scenario.equals("staff") ? "ADMIN" : "PARENT",
                        scenario.equals("missing-tenant") ? null : tenant)));
        StepVerifier.create(service.introspect("credential")).expectError(SessionExpiredException.class).verify();
    }
    @Test void dependencyFailureCannotBecomeAnAuthorizedIdentity() {
        when(users.getConversationContact(user)).thenReturn(Mono.error(new IllegalStateException("Unavailable")));
        StepVerifier.create(service.introspect("credential")).expectError(IllegalStateException.class).verify();
    }
}
