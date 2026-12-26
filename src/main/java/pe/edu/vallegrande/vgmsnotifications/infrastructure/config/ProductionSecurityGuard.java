package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import java.net.URI;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration
@Profile("prod")
public class ProductionSecurityGuard {
    private static final int MIN_MOBILE_SECRET_BYTES = 32;
    public ProductionSecurityGuard(Environment environment) {
        String secret = environment.getRequiredProperty("internal-secret");
        if (secret.isBlank()) {
            throw new IllegalStateException("Production requires an explicit internal credential");
        }
        String mobileSecret = environment.getRequiredProperty("jwt.mobile-secret");
        if (mobileSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < MIN_MOBILE_SECRET_BYTES) {
            throw new IllegalStateException("Production requires a mobile signing key of at least 32 bytes");
        }
        String issuer = environment.getRequiredProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri");
        URI uri = URI.create(issuer);
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null
                || "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost())) {
            throw new IllegalStateException("Production requires an external HTTPS OIDC issuer");
        }
        if (environment.getRequiredProperty("spring.security.oauth2.resourceserver.jwt.audience").isBlank()) {
            throw new IllegalStateException("Production requires a JWT audience");
        }
    }
}
