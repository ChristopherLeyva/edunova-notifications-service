package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetFamilyAttendanceUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.FamilyAttendanceSummaryRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.StudentAttendanceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.FamilyAttendanceRestMapper;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/mobile/attendances")
public class FamilyAttendanceRest {
    private final GetFamilyAttendanceUseCase useCase;

    public FamilyAttendanceRest(GetFamilyAttendanceUseCase useCase) {
        this.useCase = useCase;
    }

    @Operation(summary = "Summary")
    @GetMapping("/summary")
    public Flux<StudentAttendanceResponse> summary(
            @Valid @ModelAttribute FamilyAttendanceSummaryRequest query) {
        return useCase.getMyChildrenAttendance(query.startDate(), query.endDate())
                .map(FamilyAttendanceRestMapper::toResponse);
    }
}
