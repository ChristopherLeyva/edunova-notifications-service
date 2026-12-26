package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.dto.ServiceTokenResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.mapper.ServiceTokenMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;
import reactor.core.publisher.Mono;

@Component
public final class OidcServiceIdentityClientAdapter implements ServiceIdentityClientPort {
    private static final Duration TOKEN_REQUEST_TIMEOUT = Duration.ofSeconds(5);
    /** Renueva el token antes de que expire. */
    private static final long TOKEN_EXPIRY_MARGIN_SECONDS = 10;
    private static final long MAX_TOKEN_CACHE_SECONDS = 300;
    private final WebClient client;
    private final Environment environment;
    private final Map<String, Mono<ServiceTokenResponse>> tokens = new ConcurrentHashMap<>();

    public OidcServiceIdentityClientAdapter(WebClient.Builder builder, Environment environment) {
        this.client = DependencyClientConfig.translateErrors(builder.clone()).build();
        this.environment = environment;
    }

    @Override
    public Mono<String> token(String destination) {
        if (!java.util.Set.of("user", "enrollment", "institution", "parent-bootstrap").contains(destination)) {
            return Mono.error(new DependencyUnavailableException("Destino de servicio no autorizado"));
        }
        return pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.getCurrentTenantId()
                .flatMap(tenant -> token(destination, tenant));
    }

    private Mono<String> token(String destination, java.util.Optional<java.util.UUID> tenant) {
        String base = "security.service-clients." + destination + ".";
        String prefix = tenant.map(id -> base + "tenants." + id + ".")
                .filter(candidate -> environment.containsProperty(candidate + "client-id")).orElse(base);
        String scope = environment.getProperty(prefix + "scope", destination.equals("parent-bootstrap")
                ? "notifications.parent.bootstrap" : "notifications." + destination + ".read");
        return tokens.computeIfAbsent(prefix, ignored -> Mono.defer(() -> {
            String tokenUrl = environment.getProperty("security.service-token-uri", "");
            String clientId = environment.getProperty(prefix + "client-id", "");
            String secret = environment.getProperty(prefix + "client-secret", "");
            if (tokenUrl.isBlank() || clientId.isBlank() || secret.isBlank() || scope.isBlank()) {
                return Mono.error(new DependencyUnavailableException("La identidad de servicio requiere configuración"));
            }
            URI uri = URI.create(tokenUrl);
            if (uri.getHost() == null || uri.getUserInfo() != null || !java.util.Set.of("http", "https").contains(uri.getScheme())) {
                return Mono.error(new DependencyUnavailableException("Proveedor de identidad no configurado correctamente"));
            }
            return client.post().uri(uri).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData("grant_type", "client_credentials")
                            .with("client_id", clientId).with("client_secret", secret).with("scope", scope))
                    .retrieve().bodyToMono(ServiceTokenResponse.class).transform(DependencyClientConfig::requireResponse)
                    .doOnNext(response -> {
                        String token = ServiceTokenMapper.accessToken(response, scope);
                        if (!destination.equals("parent-bootstrap")) ServiceTokenMapper.requireTenant(token, java.util.Optional.empty());
                    })
                    .timeout(TOKEN_REQUEST_TIMEOUT).onErrorMap(DependencyClientConfig::translate);
        }).cache(response -> Duration.ofSeconds(Math.min(response.expiresIn() - TOKEN_EXPIRY_MARGIN_SECONDS, MAX_TOKEN_CACHE_SECONDS)),
                error -> Duration.ZERO, () -> Duration.ZERO))
                .map(response -> ServiceTokenMapper.accessToken(response, scope))
                .map(token -> destination.equals("parent-bootstrap") ? token : ServiceTokenMapper.requireTenant(token, tenant))
                .onErrorMap(DependencyClientConfig::translate);
    }
}
