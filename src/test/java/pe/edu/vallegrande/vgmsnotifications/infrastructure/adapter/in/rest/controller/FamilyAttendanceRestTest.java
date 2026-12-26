package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetFamilyAttendanceUseCase;
import reactor.core.publisher.Flux;
import static org.mockito.Mockito.*;

class FamilyAttendanceRestTest {
    @Test
    void exposesTheAdditiveFamilySummaryContractWithoutAClientSuppliedParentIdentity() {
        var useCase = mock(GetFamilyAttendanceUseCase.class);
        UUID child = UUID.randomUUID();
        LocalDate from = LocalDate.of(2025, 1, 1), to = LocalDate.of(2025, 10, 25);
        when(useCase.getMyChildrenAttendance(from, to)).thenReturn(Flux.just(
                new StudentAttendanceResult(child, "María Pérez", from, to, 10, 6, 2, 1, 0, 1, java.math.BigDecimal.valueOf(80))));
        WebTestClient.bindToController(new FamilyAttendanceRest(useCase)).build().get()
                .uri("/api/v1/mobile/attendances/summary?startDate=2025-01-01&endDate=2025-10-25")
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[0].studentId").isEqualTo(child.toString())
                .jsonPath("$[0].studentName").isEqualTo("María Pérez")
                .jsonPath("$[0].absent").isEqualTo(2)
                .jsonPath("$[0].late").isEqualTo(1)
                .jsonPath("$[0].startDate").isEqualTo("2025-01-01");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "startDate=2025-01-01",
            "startDate=invalid&endDate=2025-01-01",
            "startDate=2025-12-31&endDate=2025-01-01",
            "startDate=2024-01-01&endDate=2025-01-02",
            "startDate=9999-01-01&endDate=9999-01-02"
    })
    void rejectsInvalidRangesBeforeCallingTheUseCase(String query) {
        var useCase = mock(GetFamilyAttendanceUseCase.class);
        WebTestClient.bindToController(new FamilyAttendanceRest(useCase))
                .controllerAdvice(new GlobalExceptionHandler())
                .build().get().uri("/api/v1/mobile/attendances/summary?" + query)
                .exchange().expectStatus().isEqualTo(422);
        verifyNoInteractions(useCase);
    }
}
