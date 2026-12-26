package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.JwtMobileTokenClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException;
import reactor.test.StepVerifier;

class MobileCredentialVerificationTest {
    private final String key = UUID.randomUUID().toString() + UUID.randomUUID();
    @Test void acceptsSignedLiveCredential() throws Exception {
        var tokens = new JwtMobileTokenClientAdapter(key);
        StepVerifier.create(tokens.issue(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "test",
                        Instant.now().minusSeconds(1), Instant.now().plusSeconds(60)).flatMap(tokens::verify))
                .expectNextCount(1).verifyComplete();
    }
    @Test void rejectsWrongSignatureExpiredAndMalformedCredentials() throws Exception {
        var tokens = new JwtMobileTokenClientAdapter(key);
        var other = new JwtMobileTokenClientAdapter(UUID.randomUUID().toString() + UUID.randomUUID());
        StepVerifier.create(other.issue(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "test",
                Instant.now().minusSeconds(1), Instant.now().plusSeconds(60)).flatMap(tokens::verify))
                .expectError(SessionExpiredException.class).verify();
        StepVerifier.create(tokens.issue(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "test",
                Instant.now().minusSeconds(100), Instant.now().minusSeconds(1)).flatMap(tokens::verify))
                .expectError(SessionExpiredException.class).verify();
        StepVerifier.create(tokens.verify("invalid")).expectError(SessionExpiredException.class).verify();
    }
}
