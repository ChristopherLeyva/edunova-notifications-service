package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ApiResponseResultHandler;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.ApiVersionWebFilter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

@WebFluxTest(VersionedApiContractTest.Probe.class)
@Import({VersionedApiContractTest.Probe.class, ApiResponseResultHandler.class, ApiVersionWebFilter.class,
        TestSecurityConfig.class, GlobalExceptionHandler.class})
class VersionedApiContractTest {
    @Autowired WebTestClient client;

    @RestController
    static class Probe {
        @GetMapping("/api/v1/notifications/events") Flux<Map<String, String>> events() {
            return Flux.just(Map.of("id", "event"));
        }
        @PostMapping("/api/v1/notifications/broadcasts") Mono<ResponseEntity<Map<String, String>>> create() {
            return Mono.just(ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Map.of("id", "created")));
        }
        @DeleteMapping("/api/v1/mobile/devices/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
        Mono<Void> delete() { return Mono.empty(); }
        @GetMapping("/api/v1/mobile/attendances/summary") Mono<Object> fail() {
            return Mono.error(new BusinessException("Private diagnostic"));
        }
    }

    @Test void retiredRoutesAreNotPublished() {
        client.get().uri("/api/notifications/events").exchange().expectStatus().isNotFound();
        client.post().uri("/api/v1/notifications/broadcast").exchange().expectStatus().isNotFound();
    }
    @Test void versionedListsUseTheCommonEnvelope() {
        client.get().uri("/api/v1/notifications/events").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.success").isEqualTo(true).jsonPath("$.data[0].id").isEqualTo("event");
    }
    @Test void versionedPluralCreationPreservesStatusAndCacheHeaders() {
        client.post().uri("/api/v1/notifications/broadcasts").exchange().expectStatus().isCreated()
                .expectHeader().cacheControl(CacheControl.noStore())
                .expectBody().jsonPath("$.data.id").isEqualTo("created");
    }
    @Test void versionedNoContentRemainsEmpty() {
        client.delete().uri("/api/v1/mobile/devices/device").exchange().expectStatus().isNoContent().expectBody().isEmpty();
    }
    @Test void versionedErrorsUseControlledMessagesInTheSameEnvelope() {
        client.get().uri("/api/v1/mobile/attendances/summary").exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.success").isEqualTo(false).jsonPath("$.error.status").isEqualTo(422)
                .jsonPath("$.error.message").isEqualTo("Los datos no cumplen las reglas de la operación");
    }
}
