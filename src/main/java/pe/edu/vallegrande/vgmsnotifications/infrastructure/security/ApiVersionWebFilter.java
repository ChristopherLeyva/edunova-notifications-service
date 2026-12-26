package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ApiErrorResponseWriter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ApiRoutes;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ApiVersionWebFilter implements WebFilter {
    private final ObjectMapper json;

    public ApiVersionWebFilter(ObjectMapper json) { this.json = json; }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (!path.startsWith("/api/v1/notifications") && !path.startsWith("/api/v1/mobile")) {
            return chain.filter(exchange);
        }
        exchange.getAttributes().put(ApiRoutes.VERSIONED_REQUEST, true);
        return chain.filter(exchange)
                .onErrorResume(ResponseStatusException.class, error -> {
                    if (exchange.getResponse().isCommitted()) return Mono.error(error);
                    var status = HttpStatus.resolve(error.getStatusCode().value());
                    if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
                    String message = switch (status) {
                        case FORBIDDEN -> "No tiene permisos para realizar esta operación";
                        case NOT_FOUND -> "Recurso no encontrado";
                        case UNAUTHORIZED -> "Se requiere una sesión válida";
                        case BAD_REQUEST -> "Revise los datos de la solicitud";
                        default -> "No se pudo completar la operación";
                    };
                    return ApiErrorResponseWriter.write(exchange, json, status, message);
                });
    }
}
