package pe.edu.vallegrande.vgmsnotifications.infrastructure.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest;
import reactor.test.StepVerifier;

class ValidationMessageDisclosureTest {
    @ParameterizedTest @ValueSource(booleans={false,true})
    void bothBodyValidationBranchesRejectConstraintText(boolean methodValidation) throws Exception {
        var target=new SendRequest();
        var field=new FieldError("internalObject","notificationType",null,false,new String[]{"UnknownConstraint"},
                new Object[]{"private_table"},"SELECT private_table at internal-host:5432");
        Exception error;
        if(methodValidation){
            var binding=mock(ParameterErrors.class);when(binding.getArgument()).thenReturn(target);
            when(binding.getFieldErrors()).thenReturn(List.of(field));
            var validation=mock(HandlerMethodValidationException.class);
            when(validation.getAllValidationResults()).thenReturn(List.of(binding));error=validation;
        }else{
            var result=new BeanPropertyBindingResult(target,"internalObject");result.addError(field);
            error=new WebExchangeBindException(new MethodParameter(getClass().getDeclaredMethod("accept",SendRequest.class),0),result);
        }
        StepVerifier.create(new GlobalExceptionHandler().handleValidation(error)).assertNext(response->{
            assertThat(response.getStatusCode().value()).isEqualTo(422);
            assertThat(response.getBody().getFieldErrors()).singleElement().satisfies(value->{
                assertThat(value.getField()).isEqualTo("tipo");
                assertThat(value.getMessage()).isEqualTo("El valor enviado no es válido")
                        .doesNotContain("SELECT","private_table","internal-host","UnknownConstraint");
            });
        }).verifyComplete();
    }
    @org.junit.jupiter.api.Test
    void methodValidationNeverPublishesAnImplicitJavaParameterName() {
        var client = org.springframework.test.web.reactive.server.WebTestClient
                .bindToController(new ProbeController()).controllerAdvice(new GlobalExceptionHandler()).build();
        client.get().uri("/probe?internalLimit=0").exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.path").doesNotExist()
                .jsonPath("$.fieldErrors[0].field").isEqualTo("request");
        client.get().uri("/public-probe?limit=0").exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo("limit");
    }

    @org.junit.jupiter.api.Test
    void operationalErrorsContainNeitherRoutesNorExceptionMessages() {
        var client = org.springframework.test.web.reactive.server.WebTestClient
                .bindToController(new ProbeController()).controllerAdvice(new GlobalExceptionHandler()).build();
        client.get().uri("/private-route").exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.path").doesNotExist()
                .jsonPath("$.message").isEqualTo("Error interno");
    }

    @org.springframework.web.bind.annotation.RestController
    static class ProbeController {
        @org.springframework.web.bind.annotation.GetMapping("/probe")
        public String implicit(@org.springframework.web.bind.annotation.RequestParam
                @jakarta.validation.constraints.Min(1) int internalLimit) { return "ok"; }
        @org.springframework.web.bind.annotation.GetMapping("/public-probe")
        public String explicit(@org.springframework.web.bind.annotation.RequestParam(name = "limit")
                @jakarta.validation.constraints.Min(1) int internalLimit) { return "ok"; }
        @org.springframework.web.bind.annotation.GetMapping("/private-route")
        public String failure() { throw new IllegalStateException("SELECT password FROM internal_table"); }
    }

    private void accept(SendRequest request) { }
}
