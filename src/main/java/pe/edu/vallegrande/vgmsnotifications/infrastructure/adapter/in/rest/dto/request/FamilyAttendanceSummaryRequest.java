package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceDateRange;

public record FamilyAttendanceSummaryRequest(
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

    @AssertTrue(message = "Seleccione un rango válido de hasta un año, sin fechas futuras")
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || new AttendanceDateRange(startDate, endDate).isValid();
    }
}
