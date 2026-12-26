package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import java.util.concurrent.TimeoutException;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom.RemoteClientException;

/** HTTP status and transport errors are translated before crossing the client boundary. */
public final class DependencyClientConfig {
    private static final java.time.Duration EXCHANGE_TIMEOUT = java.time.Duration.ofSeconds(10);

    private DependencyClientConfig() {}

    public static <T> reactor.core.publisher.Mono<T> requireResponse(reactor.core.publisher.Mono<T> response) {
        return response.switchIfEmpty(reactor.core.publisher.Mono.error(
                new DependencyFailureException("El servicio remoto devolvió una respuesta vacía")));
    }

    public static WebClient.Builder translateErrors(WebClient.Builder builder) {
        return builder.defaultStatusHandler(status -> status.isError(), response -> {
            var cause = new RemoteClientException(response.statusCode().value());
            RuntimeException failure = response.statusCode().is5xxServerError()
                    ? new DependencyUnavailableException("Servicio remoto no disponible", cause)
                    : new DependencyFailureException("El servicio remoto rechazó la operación", cause);
            return response.releaseBody().thenReturn(failure);
        }).filter((request, next) -> next.exchange(request)
                .timeout(EXCHANGE_TIMEOUT)
                .onErrorMap(TimeoutException.class, error -> new DependencyUnavailableException("El servicio remoto agotó el tiempo de respuesta", error))
                .onErrorMap(WebClientRequestException.class,
                         error -> new DependencyUnavailableException("No se pudo contactar al servicio remoto", error)));
    }

    /** Relay an already validated Keycloak token so each receiver verifies the issuer and roles. */
    public static org.springframework.web.reactive.function.client.ExchangeFilterFunction relayUserToken() {
        return (request, next) -> org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                .map(org.springframework.security.core.context.SecurityContext::getAuthentication)
                .filter(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class::isInstance)
                .cast(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class)
                .filter(authentication -> authentication.isAuthenticated()
                        && !"mobile".equals(authentication.getToken().getClaimAsString("scope")))
                .map(authentication -> org.springframework.web.reactive.function.client.ClientRequest.from(request)
                        .headers(headers -> {
                            headers.remove("X-Internal-Request");
                            headers.remove("X-Internal-Secret");
                            headers.remove("X-User-Id");
                            headers.remove("X-User-Role");
                            headers.remove("X-User-Roles");
                            headers.remove("X-Tenant-Id");
                            headers.setBearerAuth(authentication.getToken().getTokenValue());
                        }).build())
                .defaultIfEmpty(request)
                .flatMap(next::exchange);
    }

    /** Used only by Attendance: the receiver introspects mobile credentials, never actor headers alone. */
    public static org.springframework.web.reactive.function.client.ExchangeFilterFunction relayMobileAttendanceToken() {
        return (request, next) -> org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                .map(org.springframework.security.core.context.SecurityContext::getAuthentication)
                .filter(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class::isInstance)
                .cast(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class)
                .filter(authentication -> authentication.isAuthenticated()
                        && "mobile".equals(authentication.getToken().getClaimAsString("scope")))
                .map(authentication -> org.springframework.web.reactive.function.client.ClientRequest.from(request)
                        .headers(headers -> {
                            headers.setBearerAuth(authentication.getToken().getTokenValue());
                            headers.set("X-Mobile-Delegation", "notifications");
                        }).build())
                .defaultIfEmpty(request).flatMap(next::exchange);
    }

    /** Attendance always receives the current actor's verified bearer; a shared secret is never sufficient. */
    public static org.springframework.web.reactive.function.client.ExchangeFilterFunction requireAttendanceCredential() {
        return (request, next) -> org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                .map(org.springframework.security.core.context.SecurityContext::getAuthentication)
                .filter(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class::isInstance)
                .cast(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class)
                .filter(authentication -> authentication.isAuthenticated()
                        && ("Bearer " + authentication.getToken().getTokenValue())
                                .equals(request.headers().getFirst("Authorization")))
                .filter(authentication -> {
                    if (!"mobile".equals(authentication.getToken().getClaimAsString("scope"))) return true;
                    String internal = request.headers().getFirst("X-Internal-Secret");
                    return internal != null && !internal.isBlank()
                            && "gateway".equals(request.headers().getFirst("X-Internal-Request"))
                            && "notifications".equals(request.headers().getFirst("X-Mobile-Delegation"));
                })
                .hasElement()
                .flatMap(verified -> verified ? next.exchange(request)
                        : reactor.core.publisher.Mono.error(new DependencyUnavailableException(
                                "Attendance requiere la identidad autenticada del usuario")));
    }

    public static reactor.core.publisher.Mono<Boolean> hasWebSession() {
        return org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> reactor.core.publisher.Mono.justOrEmpty(context.getAuthentication()))
                .ofType(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class)
                .filter(auth -> auth.isAuthenticated() && !"mobile".equals(auth.getToken().getClaimAsString("scope")))
                .hasElement();
    }

    public static org.springframework.web.reactive.function.client.ExchangeFilterFunction serviceCredential(
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort identities,
            String destination, boolean forceService) {
        return (request, next) -> org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> reactor.core.publisher.Mono.justOrEmpty(context.getAuthentication()))
                .ofType(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken.class)
                .filter(authentication -> authentication.isAuthenticated()
                        && !"mobile".equals(authentication.getToken().getClaimAsString("scope")))
                .hasElement().flatMap(userSession -> {
                    if (userSession && !forceService) return next.exchange(request);
                    String original = request.url().getRawPath();
                    String prefix = switch (destination) {
                        case "user", "parent-bootstrap" -> "/api/v1/users";
                        case "institution" -> "/api/v1/institutions";
                        case "enrollment" -> original.startsWith("/api/v1/enrollments")
                                ? "/api/v1/enrollments" : "/api/enrollments";
                        default -> throw new IllegalArgumentException("Unsupported service destination");
                    };
                    if (!(original.equals(prefix) || original.startsWith(prefix + "/"))) {
                        return reactor.core.publisher.Mono.error(new DependencyUnavailableException("Ruta de servicio no autorizada"));
                    }
                    // User, Institution y Enrollment publican sus rutas internas versionadas;
                    // User ya no acepta /api/internal sin versión (responde 404).
                    String path = "/api/v1/internal/notifications/" + switch (destination) {
                        case "user", "parent-bootstrap" -> "users";
                        case "institution" -> "institutions";
                        default -> "enrollments";
                    } + original.substring(prefix.length());
                    java.net.URI target = org.springframework.web.util.UriComponentsBuilder.fromUri(request.url())
                            .replacePath(path).build(true).toUri();
                    return identities.token(destination).switchIfEmpty(reactor.core.publisher.Mono.error(
                                    new DependencyUnavailableException("No se obtuvo una identidad de servicio")))
                            .flatMap(token -> next.exchange(org.springframework.web.reactive.function.client.ClientRequest.from(request)
                                    .url(target).headers(headers -> {
                                        for (String header : java.util.List.of("X-Internal-Request", "X-Internal-Secret",
                                                "X-User-Id", "X-User-Role", "X-User-Roles", "X-User-Email", "X-Tenant-Id", "X-Notifications-Context-Key")) {
                                            headers.remove(header);
                                        }
                                        headers.setBearerAuth(token);
                                    }).build()));
                });
    }

    public static RuntimeException timeout(TimeoutException error) {
        return new DependencyUnavailableException("Tiempo de espera del servicio remoto agotado", error);
    }

    public static Throwable translate(Throwable error) {
        if (error instanceof DependencyFailureException || error instanceof DependencyUnavailableException
                || error instanceof pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException) return error;
        if (error instanceof TimeoutException timeout) return timeout(timeout);
        if (error instanceof WebClientRequestException
                || error instanceof io.github.resilience4j.circuitbreaker.CallNotPermittedException) {
            return new DependencyUnavailableException("No se pudo contactar al servicio remoto", error);
        }
        return new DependencyFailureException("Respuesta inválida del servicio remoto", error);
    }
}
