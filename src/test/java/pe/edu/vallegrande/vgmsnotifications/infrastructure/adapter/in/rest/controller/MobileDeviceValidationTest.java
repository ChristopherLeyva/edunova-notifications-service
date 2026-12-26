package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AuthenticateMobileUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.MobileRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class MobileDeviceValidationTest {

    @Test
    void oversizedDeviceNameIsRejectedBeforeUpdatingTheUseCase() {
        AuthenticateMobileUseCase useCase = mock(AuthenticateMobileUseCase.class);
        var client = WebTestClient.bindToController(new MobileAuthRest(useCase, new MobileRestMapper()))
                .controllerAdvice(new GlobalExceptionHandler()).build();

        client.put().uri("/api/v1/mobile/devices/" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"deviceName\":\"" + "x".repeat(256) + "\",\"trusted\":false}")
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.hasItem("deviceName"))
                .jsonPath("$.fieldErrors[0].message")
                .isEqualTo("La longitud del valor no está permitida");
        verifyNoInteractions(useCase);
    }
}
