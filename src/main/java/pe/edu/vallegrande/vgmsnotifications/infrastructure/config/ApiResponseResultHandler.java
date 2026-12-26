package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import org.springframework.http.HttpStatus;
import java.lang.reflect.Method;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.HandlerResult;
import org.springframework.web.reactive.HandlerResultHandler;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.result.method.annotation.ResponseBodyResultHandler;
import org.springframework.web.reactive.result.method.annotation.ResponseEntityResultHandler;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ApiResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.CustomErrorResponse;

@Component
public class ApiResponseResultHandler implements HandlerResultHandler, Ordered {
    private static final MethodParameter RESPONSE_TYPE = responseType();
    private final ResponseBodyResultHandler bodies;
    private final ResponseEntityResultHandler entities;

    public ApiResponseResultHandler(ServerCodecConfigurer codecs, RequestedContentTypeResolver contentTypes) {
        bodies = new ResponseBodyResultHandler(codecs.getWriters(), contentTypes);
        entities = new ResponseEntityResultHandler(codecs.getWriters(), contentTypes);
    }

    @Override public int getOrder() { return -1; }

    @Override
    public boolean supports(HandlerResult result) {
        String owner = result.getReturnTypeSource().getContainingClass().getPackageName();
        return owner.startsWith("pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller")
                || owner.equals("pe.edu.vallegrande.vgmsnotifications.infrastructure.exception");
    }

    @Override
    public Mono<Void> handleResult(ServerWebExchange exchange, HandlerResult result) {
        if (!Boolean.TRUE.equals(exchange.getAttribute(ApiRoutes.VERSIONED_REQUEST))) {
            return entities.supports(result) ? entities.handleResult(exchange, result) : bodies.handleResult(exchange, result);
        }
        Mono<?> value = body(result.getReturnValue());
        var response = value.<ResponseEntity<?>>map(item -> envelope(exchange, item))
                .switchIfEmpty(Mono.fromSupplier(() -> emptyResponse(exchange)));
        var wrapped = new HandlerResult(result.getHandler(), response, RESPONSE_TYPE, result.getBindingContext());
        return entities.handleResult(exchange, wrapped);
    }

    private Mono<?> body(Object value) {
        if (value instanceof Flux<?> items) return items.collectList();
        if (value instanceof Mono<?> item) return item;
        return Mono.justOrEmpty(value);
    }

    private ResponseEntity<?> envelope(ServerWebExchange exchange, Object value) {
        if (value instanceof ResponseEntity<?> entity) {
            if (entity.getStatusCode().value() == HttpStatus.NO_CONTENT.value()) return entity;
            return ResponseEntity.status(entity.getStatusCode()).headers(entity.getHeaders()).body(payload(entity.getBody()));
        }
        var status = exchange.getResponse().getStatusCode();
        return ResponseEntity.status(status == null ? HttpStatus.OK.value() : status.value()).body(payload(value));
    }

    private ApiResponse<?> payload(Object value) {
        return value instanceof CustomErrorResponse error ? ApiResponse.failure(error) : ApiResponse.success(value);
    }

    private ResponseEntity<?> emptyResponse(ServerWebExchange exchange) {
        var status = exchange.getResponse().getStatusCode();
        if (status != null && status.value() == HttpStatus.NO_CONTENT.value()) return ResponseEntity.noContent().build();
        return ResponseEntity.status(status == null ? HttpStatus.OK.value() : status.value()).body(ApiResponse.success(null));
    }

    private static MethodParameter responseType() {
        try {
            Method method = ApiResponseResultHandler.class.getDeclaredMethod("responseSignature");
            return new MethodParameter(method, -1);
        } catch (NoSuchMethodException error) { throw new ExceptionInInitializerError(error); }
    }

    private static Mono<ResponseEntity<ApiResponse<Object>>> responseSignature() { return Mono.empty(); }
}
