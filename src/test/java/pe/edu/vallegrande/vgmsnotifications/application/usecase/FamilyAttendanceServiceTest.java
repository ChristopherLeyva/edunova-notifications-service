package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AttendanceClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FamilyAttendanceServiceTest {
    private final CallerClientPort callers = mock(CallerClientPort.class);
    private final UserClientPort users = mock(UserClientPort.class);
    private final AttendanceClientPort attendance = mock(AttendanceClientPort.class);
    private final FamilyAttendanceService service = new FamilyAttendanceService(callers, users, attendance);
    private final UUID parent = UUID.randomUUID();
    private final UUID school = UUID.randomUUID();
    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 10, 1);

    @Test
    void consultsOnlyLinkedChildrenWithParentIdentityAndSchool() {
        UUID child = UUID.randomUUID();
        when(users.getUser(child)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(
                child, "María", "Rojas", school.toString(), true)));
        when(callers.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(parent, "PARENT", school.toString())));
        when(users.getParentChildren(parent)).thenReturn(Mono.just(List.of(child, child)));
        when(attendance.getStudentSummary(child, from, to, parent, "PARENT", school.toString()))
                .thenReturn(Mono.just(new StudentAttendanceResult(child, "María", from, to, 10, 6, 2, 1, 0, 1, java.math.BigDecimal.valueOf(80))));
        StepVerifier.create(service.getMyChildrenAttendance(from, to))
                .assertNext(summary -> {
                    assertThat(summary.studentId()).isEqualTo(child);
                    assertThat(summary.absent()).isEqualTo(2);
                }).verifyComplete();
        verify(attendance, times(1)).getStudentSummary(child, from, to, parent, "PARENT", school.toString());
    }

    @Test
    void parentWithoutInstitutionCannotQueryAnyChild() {
        when(callers.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(parent, "PARENT", null)));
        StepVerifier.create(service.getMyChildrenAttendance(from, to)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(users, attendance);
    }

    @Test
    void remoteFailureIsNotReportedAsZeroAbsences() {
        UUID child = UUID.randomUUID();
        when(users.getUser(child)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(
                child, "María", "Rojas", school.toString(), true)));
        when(callers.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(parent, "PARENT", school.toString())));
        when(users.getParentChildren(parent)).thenReturn(Mono.just(List.of(child)));
        when(attendance.getStudentSummary(child, from, to, parent, "PARENT", school.toString()))
                .thenReturn(Mono.error(new IllegalStateException("Attendance unavailable")));
        StepVerifier.create(service.getMyChildrenAttendance(from, to)).expectError(IllegalStateException.class).verify();
    }
    @Test
    void missingCallerCannotBecomeAnEmptySuccessfulSummary() {
        when(callers.resolveWithTenant()).thenReturn(Mono.empty());
        StepVerifier.create(service.getMyChildrenAttendance(from, to))
                .expectError(BusinessException.class).verify();
        verifyNoInteractions(users, attendance);
    }

    @Test
    void linkedChildFromAnotherInstitutionIsDeniedBeforeAttendanceIsCalled() {
        UUID child = UUID.randomUUID();
        when(callers.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(parent, "PARENT", school.toString())));
        when(users.getParentChildren(parent)).thenReturn(Mono.just(List.of(child)));
        when(users.getUser(child)).thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(
                child, "María", "Rojas", UUID.randomUUID().toString(), true)));
        StepVerifier.create(service.getMyChildrenAttendance(from, to))
                .expectError(BusinessException.class).verify();
        verifyNoInteractions(attendance);
    }
}
