package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPublisherClientPort;
import reactor.core.publisher.Mono;

@Component
public class JwtEventPublisherClientAdapter implements EventPublisherClientPort {
    private final Environment environment;
    private final BusinessErrors failures;

    public JwtEventPublisherClientAdapter(Environment environment, BusinessErrors failures) {
        this.environment = environment;
        this.failures = failures;
    }

    public static final String PUBLISH_AUTHORITY = "NOTIFICATIONS_EVENT_PUBLISH";

    public boolean isConfiguredServiceAccount(org.springframework.security.oauth2.jwt.Jwt jwt) {
        String client = jwt.getClaimAsString("azp");
        return client != null && !client.isBlank()
                && ("service-account-" + client).equals(jwt.getClaimAsString("preferred_username"))
                && java.util.List.of("attendance", "grading", "evaluation").stream()
                        .anyMatch(source -> client.equals(environment.getProperty("security.event-publishers." + source)));
    }

    @Override
    public Mono<Void> requirePublisher(String sourceService, UUID tenantId) {
        if (tenantId == null || tenantId.equals(new UUID(0, 0)) || sourceService == null || !sourceService.matches("[a-z][a-z0-9-]{0,49}")) {
            return Mono.error(failures.forbidden("Emisor de eventos no autorizado"));
        }
        String expectedClient = environment.getProperty("security.event-publishers." + sourceService, "");
        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> Mono.justOrEmpty(context.getAuthentication()))
                .filter(org.springframework.security.core.Authentication::isAuthenticated)
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(JwtAuthenticationToken::getToken)
                .filter(jwt -> !expectedClient.isBlank()
                        && expectedClient.equals(jwt.getClaimAsString("azp"))
                        && ("service-account-" + expectedClient).equals(jwt.getClaimAsString("preferred_username"))
                        && (tenantId.toString().equals(jwt.getClaimAsString("tenantId"))
                                || (jwt.getClaimAsString("tenantId") == null
                                        && tenantId.toString().equals(jwt.getClaimAsString("tenant_id")))))
                .switchIfEmpty(Mono.error(failures.forbidden("Emisor o institución no autorizados")))
                .then();
    }
}
