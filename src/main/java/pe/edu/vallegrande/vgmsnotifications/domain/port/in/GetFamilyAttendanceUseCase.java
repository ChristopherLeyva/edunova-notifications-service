package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import java.time.LocalDate;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import reactor.core.publisher.Flux;

public interface GetFamilyAttendanceUseCase {
    Flux<StudentAttendanceResult> getMyChildrenAttendance(LocalDate startDate, LocalDate endDate);
}
