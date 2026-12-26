package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import java.time.LocalDate;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceDateRange;
import org.springframework.stereotype.Service;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetFamilyAttendanceUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AttendanceClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import reactor.core.publisher.Flux;

@Service
public class FamilyAttendanceService implements GetFamilyAttendanceUseCase {
    private final CallerClientPort callers;
    private final UserClientPort users;
    private final AttendanceClientPort attendance;

    public FamilyAttendanceService(CallerClientPort callers, UserClientPort users, AttendanceClientPort attendance) {
        this.callers = callers;
        this.users = users;
        this.attendance = attendance;
    }

    @Override
    public Flux<StudentAttendanceResult> getMyChildrenAttendance(LocalDate startDate, LocalDate endDate) {
        if (!new AttendanceDateRange(startDate, endDate).isValid()) {
            return Flux.error(new BusinessException("Seleccione un rango válido de hasta un año, sin fechas futuras"));
        }
        return callers.resolveWithTenant()
                .switchIfEmpty(reactor.core.publisher.Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "Se requiere identidad e institución verificadas")))
                .flatMapMany(actor -> {
            if (actor.userId() == null || !UserRole.PARENT.matches(actor.role()) || !actor.hasTenant()) {
                return Flux.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere la sesión del apoderado y su institución"));
            }
            return users.getParentChildren(actor.userId()).flatMapMany(Flux::fromIterable).distinct()
                    .concatMap(child -> users.getUser(child)
                            .filter(profile -> child.equals(profile.id()) && profile.active()
                                    && actor.tenantId().equals(profile.tenantId()))
                            .switchIfEmpty(reactor.core.publisher.Mono.error(new BusinessException(
                                    FailureReason.ACCESS_DENIED, "Estudiante no disponible en esta institución")))
                            .then(reactor.core.publisher.Mono.defer(() -> attendance.getStudentSummary(
                                    child, startDate, endDate, actor.userId(), actor.role(), actor.tenantId()))));
        });
    }
}
