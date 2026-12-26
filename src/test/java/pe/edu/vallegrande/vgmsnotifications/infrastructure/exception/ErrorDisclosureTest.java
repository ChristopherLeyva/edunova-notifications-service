package pe.edu.vallegrande.vgmsnotifications.infrastructure.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import reactor.test.StepVerifier;

class ErrorDisclosureTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private static final String INTERNAL_DETAILS = "SELECT * FROM private_table at internal-service";

    @Test
    void neitherBusinessNorDependencyErrorsExposeExceptionText() {
        StepVerifier.create(handler.handleException(new BusinessException(INTERNAL_DETAILS)))
                .assertNext(response -> assertThat(response.getBody().getMessage()).doesNotContain("SELECT", "private_table"))
                .verifyComplete();
        StepVerifier.create(handler.handleException(new DependencyFailureException(INTERNAL_DETAILS)))
                .assertNext(response -> {
                    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(response.getBody().getMessage()).doesNotContain("SELECT", "internal-service");
                }).verifyComplete();
    }

    @Test
    void unmappedValidationPathsNeverExposeJavaPropertyNames() throws Exception {
        var target = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest();
        var binding = new org.springframework.validation.BeanPropertyBindingResult(target, "internalController");
        binding.addError(new org.springframework.validation.FieldError("internalController", "internalSecretPath", "Revise el dato"));
        var method = getClass().getDeclaredMethod("accept", target.getClass());
        var error = new org.springframework.web.bind.support.WebExchangeBindException(
                new org.springframework.core.MethodParameter(method, 0), binding);
        StepVerifier.create(handler.handleValidation(error)).assertNext(response -> {
            assertThat(response.getBody().getFieldErrors()).singleElement()
                    .satisfies(field -> assertThat(field.getField()).isEqualTo("request"));
        }).verifyComplete();
    }

    private void accept(pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest request) { }

    @Test
    void frameworkHttpReasonsAreNotReturnedToTheClient() {
        StepVerifier.create(handler.handleException(new ResponseStatusException(HttpStatus.BAD_REQUEST, INTERNAL_DETAILS)))
                .assertNext(response -> assertThat(response.getBody().getMessage()).doesNotContain("SELECT", "private_table"))
                .verifyComplete();
    }
}
