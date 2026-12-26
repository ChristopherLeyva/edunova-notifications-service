package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.server.BearerTokenServerAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.server.BearerTokenServerAccessDeniedHandler;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ApiRoutes;

public class ApiAuthenticationErrors implements ServerAuthenticationEntryPoint, ServerAccessDeniedHandler {
    private final ObjectMapper json;
    private final BearerTokenServerAuthenticationEntryPoint entryPoint = new BearerTokenServerAuthenticationEntryPoint();
    private final BearerTokenServerAccessDeniedHandler denied = new BearerTokenServerAccessDeniedHandler();

    public ApiAuthenticationErrors(ObjectMapper json) { this.json = json; }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException failure) {
        if (!isVersioned(exchange)) return entryPoint.commence(exchange, failure);
        exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return write(exchange, HttpStatus.UNAUTHORIZED, "Se requiere una sesión válida");
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException failure) {
        return isVersioned(exchange) ? write(exchange, HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta operación")
                : denied.handle(exchange, failure);
    }

    private boolean isVersioned(ServerWebExchange exchange) {
        return Boolean.TRUE.equals(exchange.getAttribute(ApiRoutes.VERSIONED_REQUEST));
    }

    private Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String message) {
        return pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ApiErrorResponseWriter.write(exchange, json, status, message);
    }
}
