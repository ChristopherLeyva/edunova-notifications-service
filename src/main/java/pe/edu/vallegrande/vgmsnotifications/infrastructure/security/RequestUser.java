package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import reactor.core.publisher.Mono;

import java.util.Optional;
import java.util.UUID;

/**
 * Identidad del usuario autenticado tal como la resuelve vg-ms-user y la estampa el
 * gateway en X-User-Id: es el id del registro en la base de datos, que no siempre es
 * el sub de Keycloak. Solo se deposita en el contexto cuando GatewayTrustWebFilter
 * confirma el secreto interno, asi que un cliente externo no puede elegir su identidad.
 */
public final class RequestUser {

    public static final String KEY = RequestUser.class.getName() + ".userId";

    private RequestUser() {}

    /**
     * Id confiado por el gateway, o vacio si la peticion no vino del gateway.
     * Nunca se completa sin valor: siempre emite un Optional.
     */
    public static Mono<Optional<UUID>> getCurrentUserId() {
        return Mono.deferContextual(ctx -> {
            if (!ctx.hasKey(KEY)) {
                return Mono.just(Optional.empty());
            }
            Object value = ctx.get(KEY);
            if (value instanceof UUID userId) {
                return Mono.just(Optional.of(userId));
            }
            return Mono.just(Optional.empty());
        });
    }
}
