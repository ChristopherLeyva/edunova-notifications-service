package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class SensitiveLogSecurityTest {
    @Test
    void exceptionDetailsCannotLeakCredentialsIntoLogsOrPublicErrors(CapturedOutput output) {
        String privateDetail = "Authorization=Bearer private-token password=private-password";
        var response = new GlobalExceptionHandler().handleException(new IllegalStateException(privateDetail, new java.io.IOException(privateDetail))).block();
        assertThat(output.getAll()).contains("IllegalStateException", "Caused by:", "java.io.IOException", "SensitiveLogSecurityTest.java:").doesNotContain(privateDetail)
                .doesNotContain("private-token").doesNotContain("private-password");
        assertThat(response.getBody().getMessage()).doesNotContain("private-token").isEqualTo("Error interno");
    }
    @Test
    void asynchronousPollingLogsSafeCauseAndStack(CapturedOutput output) {
        var repository = org.mockito.Mockito.mock(
                pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort.class);
        var useCase = org.mockito.Mockito.mock(
                pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationEventUseCase.class);
        org.mockito.Mockito.when(repository.findPendingForRetry(org.mockito.ArgumentMatchers.any()))
                .thenReturn(reactor.core.publisher.Flux.error(new IllegalStateException("password=private-polling",
                        new java.io.IOException("Bearer private-polling"))));
        new pe.edu.vallegrande.vgmsnotifications.infrastructure.config.NotificationEventScheduler(repository, useCase)
                .pollPendingEvents().onErrorComplete().block();
        assertThat(output.getAll()).contains("Event polling failed", "Caused by:", "java.io.IOException",
                "SensitiveLogSecurityTest.java:").doesNotContain("private-polling");
    }
}
