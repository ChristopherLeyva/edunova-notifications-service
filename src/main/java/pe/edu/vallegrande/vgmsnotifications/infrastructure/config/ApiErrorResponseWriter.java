package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ApiResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.CustomErrorResponse;

public final class ApiErrorResponseWriter {
    private ApiErrorResponseWriter() {}
    public static Mono<Void> write(ServerWebExchange exchange, ObjectMapper json, HttpStatus status, String message) {
        return Mono.fromCallable(() -> json.writeValueAsBytes(ApiResponse.failure(
                CustomErrorResponse.of(status.value(), status.name(), message))))
                .flatMap(bytes -> {
                    var response = exchange.getResponse();
                    response.setStatusCode(status);
                    response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                    return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
                });
    }
}
