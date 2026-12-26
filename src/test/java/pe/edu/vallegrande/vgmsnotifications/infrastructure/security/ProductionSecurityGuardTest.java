package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ProductionSecurityGuard;

import static org.assertj.core.api.Assertions.*;

class ProductionSecurityGuardTest {
    private MockEnvironment environment() {
        return new MockEnvironment()
                .withProperty("internal-secret", java.util.UUID.randomUUID().toString())
                .withProperty("jwt.mobile-secret", java.util.UUID.randomUUID().toString())
                .withProperty("spring.security.oauth2.resourceserver.jwt.audience", "edunova-services")
                .withProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri", "https://identity.school.example/realms/school");
    }

    @Test
    void productionRejectsEmptyInternalCredentials() {
        assertThatThrownBy(() -> new ProductionSecurityGuard(environment().withProperty("internal-secret", "")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void productionRejectsDevelopmentIssuer() {
        assertThatThrownBy(() -> new ProductionSecurityGuard(environment().withProperty(
                "spring.security.oauth2.resourceserver.jwt.issuer-uri", "http://localhost:8080/realms/edunova")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void productionAcceptsExplicitExternalIssuerAndConfiguredCredential() {
        assertThatCode(() -> new ProductionSecurityGuard(environment())).doesNotThrowAnyException();
    }
    @Test
    void productionAcceptsTheExistingGatewayCredentialContract() {
        var configured = environment().withProperty("internal-secret", java.util.UUID.randomUUID().toString().substring(0, 22));
        assertThatCode(() -> new ProductionSecurityGuard(configured)).doesNotThrowAnyException();
    }

    @Test
    void productionRejectsBlankInternalCredentials() {
        assertThatThrownBy(() -> new ProductionSecurityGuard(environment().withProperty("internal-secret", "   ")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void productionRejectsShortMobileSigningKeys() {
        assertThatThrownBy(() -> new ProductionSecurityGuard(environment().withProperty("jwt.mobile-secret", "short")))
                .isInstanceOf(IllegalStateException.class);
    }
}
