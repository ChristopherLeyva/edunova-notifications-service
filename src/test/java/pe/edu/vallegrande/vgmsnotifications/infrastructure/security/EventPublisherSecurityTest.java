package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.JwtEventPublisherClientAdapter;
import reactor.test.StepVerifier;

class EventPublisherSecurityTest {
    private final UUID school = UUID.randomUUID();
    private final JwtEventPublisherClientAdapter publisher = new JwtEventPublisherClientAdapter(
            new MockEnvironment().withProperty("security.event-publishers.attendance", "vg-ms-attendance"),
            new BusinessErrors());

    @Test
    void anUnverifiedAuthenticationCannotPublish() {
        var identity = authentication(school, "vg-ms-attendance");
        identity.setAuthenticated(false);
        StepVerifier.create(publisher.requirePublisher("attendance", school)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(identity)))
                .expectError(BusinessException.class).verify();
    }

    @Test
    void configuredServiceAccountMayPublishForItsVerifiedInstitution() {
        StepVerifier.create(publisher.requirePublisher("attendance", school)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication(school, "vg-ms-attendance"))))
                .verifyComplete();
    }

    @Test
    void serviceAccountCannotClaimAnotherInstitution() {
        StepVerifier.create(publisher.requirePublisher("attendance", UUID.randomUUID())
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication(school, "vg-ms-attendance"))))
                .expectError(BusinessException.class).verify();
    }

    @Test
    void anotherClientCannotClaimAttendanceAsItsSource() {
        StepVerifier.create(publisher.requirePublisher("attendance", school)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication(school, "vg-ms-grading"))))
                .expectError(BusinessException.class).verify();
    }

    private JwtAuthenticationToken authentication(UUID institution, String client) {
        Jwt jwt = Jwt.withTokenValue("verified-by-resource-server").header("alg", "RS256")
                .subject(UUID.randomUUID().toString()).claim("azp", client)
                .claim("preferred_username", "service-account-" + client)
                .claim("tenantId", institution.toString()).build();
        return new JwtAuthenticationToken(jwt, List.of());
    }
}
