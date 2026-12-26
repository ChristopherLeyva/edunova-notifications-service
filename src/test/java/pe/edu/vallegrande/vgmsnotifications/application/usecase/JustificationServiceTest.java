package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.CreateJustificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.RejectJustificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AttendanceClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.JustificationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDate;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * Pruebas del flujo de justificación de faltas (padre → personal).
 *
 * Es el único flujo donde un fallo NO se ve en pantalla: si attendance no aplica
 * el cambio F → J, el código lo revierte en silencio para no dejar la falta
 * "justificada" sin que nadie lo sepa. Eso solo se comprueba probándolo.
 */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("JustificationService")
class JustificationServiceTest {

    private static final UUID PARENT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID STUDENT_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID STAFF_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final Long ATTENDANCE_ID = 77L;
    private static final UUID SCHOOL = UUID.randomUUID();

    @Mock private JustificationRepositoryPort repository;
    @Mock private AttendanceClientPort attendanceClient;
    @Mock private pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort identityProvider;
    @Mock private UserClientPort userServiceClient;
    @Mock private NotificationService sendUseCase;

    private JustificationService service;

    @BeforeEach
    void setUp() {
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        PARENT_ID, "PARENT", SCHOOL.toString())));
        service = new JustificationService(repository, attendanceClient, userServiceClient, sendUseCase, identityProvider, new BusinessErrors());
    }

    private AttendanceRecord absence(LocalDate date) {
        return new AttendanceRecord(ATTENDANCE_ID, STUDENT_ID.toString(), "Juan Pérez", "F", date, null, null);
    }

    private CreateJustificationCommand command() {
        CreateJustificationCommand request = new CreateJustificationCommand();
        request.setAttendanceId(ATTENDANCE_ID);
        request.setNote("  Certificado medico  ");
        request.setEvidenceUrl(" https://cloudinary/evidencia.jpg ");
        return request;
    }

    private void registeredChild() {
        when(userServiceClient.getParentChildren(PARENT_ID)).thenReturn(Mono.just(List.of(STUDENT_ID)));
    }

    // ─────────────────────────────────────────────
    // 1. El plazo de 2 días
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("Caso negativo: una falta de hace 4 días ya no se puede justificar (límite de 2 días naturales)")
    void createRejectsAbsenceOutsideEligibilityWindow() {
        LocalDate previousDate = LocalDate.now(BUSINESS_ZONE).minusDays(4);
        when(attendanceClient.getAttendance(eq(ATTENDANCE_ID), eq(PARENT_ID), any(), any())).thenReturn(Mono.just(absence(previousDate)));
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.empty());

        StepVerifier.create(service.create(PARENT_ID, command(), null))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(BusinessException.class);
                    assertThat(e.getMessage()).contains("Plazo vencido");
                })
                .verify();

        // Ni se guarda la solicitud ni se avisa al personal.
        verify(repository, never()).save(any());
        verify(sendUseCase, never()).send(any());
    }

    @Test
    @DisplayName("Caso límite: una falta de ayer sí se puede justificar")
    void createAcceptsYesterdayAbsence() {
        registeredChild();
        when(attendanceClient.getAttendance(eq(ATTENDANCE_ID), eq(PARENT_ID), any(), any()))
                .thenReturn(Mono.just(absence(LocalDate.now(BUSINESS_ZONE).minusDays(1))));
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.empty());
        when(repository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(userServiceClient.getUser(PARENT_ID))
                .thenReturn(Mono.just(new UserProfile(PARENT_ID, "María", "González", null, true)));
        when(userServiceClient.getManagementStaff()).thenReturn(Mono.just(List.of(STAFF_ID)));
        when(sendUseCase.send(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.create(PARENT_ID, command(), null))
                .assertNext(response -> {
                    assertThat(response.status()).isEqualTo(Justification.STATUS_PENDING);
                    assertThat(response.note()).isEqualTo("Certificado medico"); // recortada
                })
                .verifyComplete();

        verify(sendUseCase).send(any(SendNotificationCommand.class));
    }

    @Test
    @DisplayName("El aviso al personal lleva un titulo legible, no el codigo del tipo")
    void staffNoticeHasReadableTitle() {
        registeredChild();
        when(attendanceClient.getAttendance(eq(ATTENDANCE_ID), eq(PARENT_ID), any(), any()))
                .thenReturn(Mono.just(absence(LocalDate.now(BUSINESS_ZONE).minusDays(1))));
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.empty());
        when(repository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(userServiceClient.getUser(PARENT_ID))
                .thenReturn(Mono.just(new UserProfile(PARENT_ID, "María", "González", null, true)));
        when(userServiceClient.getManagementStaff()).thenReturn(Mono.just(List.of(STAFF_ID)));
        when(sendUseCase.send(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.create(PARENT_ID, command(), null))
                .expectNextCount(1).verifyComplete();

        var capturedRequest = org.mockito.ArgumentCaptor.forClass(SendNotificationCommand.class);
        verify(sendUseCase).send(capturedRequest.capture());
        // Sin titulo, notifications guarda el tipo como titulo y el apoderado ve
        // "justificacion_solicitud" en su bandeja.
        assertThat(capturedRequest.getValue().getTitle())
                .isEqualTo("Solicitud de justificación de Juan Pérez");
    }

    // ─────────────────────────────────────────────
    // 2. Aprobar cambia la falta a justificada
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("Caso positivo: al aprobar, attendance recibe el cambio F → J y la solicitud queda APROBADA")
    void approvalUpdatesAttendanceAndJustification() {
        useStaffIdentity();
        Justification pendingRequest = pendingRequest();
        when(repository.findById(pendingRequest.getId())).thenReturn(Mono.just(pendingRequest));
        when(repository.updateStatus(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(attendanceClient.justify(anyLong(), anyString(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.approve(pendingRequest.getId(), STAFF_ID))
                .assertNext(response -> assertThat(response.status())
                        .isEqualTo(Justification.STATUS_APPROVED))
                .verifyComplete();

        ArgumentCaptor<Long> attendance = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<UUID> staffMember = ArgumentCaptor.forClass(UUID.class);
        verify(attendanceClient).justify(attendance.capture(), anyString(), anyString(),
                anyString(), staffMember.capture(), eq("DIRECTOR"), eq(SCHOOL.toString()));
        assertThat(attendance.getValue()).isEqualTo(ATTENDANCE_ID);
        assertThat(staffMember.getValue()).isEqualTo(STAFF_ID);
    }

    // ─────────────────────────────────────────────
    // 3. La compensación: si attendance falla, se revierte
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("Caso crítico: si attendance no puede aplicar el cambio, la solicitud vuelve a PENDIENTE")
    void approvalFailureRevertsTheJustification() {
        useStaffIdentity();
        Justification pendingRequest = pendingRequest();
        when(repository.findById(pendingRequest.getId())).thenReturn(Mono.just(pendingRequest));
        when(repository.updateStatus(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(attendanceClient.justify(anyLong(), anyString(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(Mono.error(new RuntimeException("attendance no responde")));
        when(repository.revertApproval(pendingRequest.getId())).thenReturn(Mono.empty());

        StepVerifier.create(service.approve(pendingRequest.getId(), STAFF_ID))
                .expectError(RuntimeException.class)
                .verify();

        // Esto es lo que evita que la falta quede "justificada" sin avisar a nadie.
        verify(repository).revertApproval(pendingRequest.getId());
    }

    // ─────────────────────────────────────────────
    // 4. El padre solo ve sus propias solicitudes
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("Caso positivo: el padre solo ve las solicitudes de sus hijos, nunca las de otro")
    void listOwnJustificationsReturnsOnlyParentRecords() {
        UUID otherParent = UUID.fromString("20000000-0000-0000-0000-000000000099");
        Justification owned = pendingRequest();
        Justification foreignRequest = pendingRequest();
        foreignRequest.setParentId(otherParent);
        when(repository.findByParentId(PARENT_ID)).thenReturn(reactor.core.publisher.Flux.just(owned));
        when(repository.findByParentId(otherParent)).thenReturn(reactor.core.publisher.Flux.just(foreignRequest));

        StepVerifier.create(service.listOwnJustifications(PARENT_ID))
                .assertNext(itemsList -> assertThat(itemsList).hasSize(1))
                .verifyComplete();

        // Se consulta al repositorio con ESTE padre: las solicitudes de otro
        // apoderado nunca entran en la respuesta.
        verify(repository).findByParentId(PARENT_ID);
        verify(repository, never()).findByParentId(otherParent);
    }

    private Justification pendingRequest() {
        Justification justification = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.justification();
        justification.setId(UUID.fromString("40000000-0000-0000-0000-000000000001"));
        justification.setAttendanceId(ATTENDANCE_ID);
        justification.setStudentId(STUDENT_ID);
        justification.setStudentName("Juan Pérez");
        justification.setParentId(PARENT_ID);
        justification.setAbsenceDate(LocalDate.now(BUSINESS_ZONE).minusDays(1));
        justification.setNote("Certificado medico");
        justification.setEvidenceUrl("https://cloudinary/evidencia.jpg");
        justification.setStatus(Justification.STATUS_PENDING);
        justification.setTenantId(SCHOOL);
        return justification;
    }

    private void useStaffIdentity() {
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        STAFF_ID, "DIRECTOR", SCHOOL.toString())));
    }

    @Test
    @DisplayName("attendance recibe el rol y la sede del llamante, no un rol fijo")
    void attendanceReceivesCallerRoleAndTenant() {
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        PARENT_ID, "PARENT", "sede-abc")));
        when(userServiceClient.getParentChildren(PARENT_ID))
                .thenReturn(Mono.just(java.util.List.of(STUDENT_ID)));
        when(attendanceClient.getAbsencesByStudent(anyString(), any(), any(), any()))
                .thenReturn(Mono.just(java.util.List.of()));

        StepVerifier.create(service.listEligibleAbsences(PARENT_ID))
                .expectNextCount(1).verifyComplete();

        // El defecto: el cliente fijaba "SECRETARY" en las cuatro llamadas y nunca
        // mandaba sede, asi que un apoderado consultaba con nivel de secretaria y
        // attendance no podia acotar a un colegio.
        verify(attendanceClient).getAbsencesByStudent(eq(STUDENT_ID.toString()), eq(PARENT_ID),
                eq("PARENT"), eq("sede-abc"));
    }

    @Test
    void eligibleAbsencesExcludeNonAbsencesOldDatesAndPendingRequests() {
        registeredChild();
        var yesterday = absence(LocalDate.now(BUSINESS_ZONE).minusDays(1));
        var today = new AttendanceRecord(78L, STUDENT_ID.toString(), "Juan Pérez", "F", LocalDate.now(BUSINESS_ZONE), null, null);
        var pending = new AttendanceRecord(79L, STUDENT_ID.toString(), "Juan Pérez", "F", LocalDate.now(BUSINESS_ZONE), null, null);
        when(attendanceClient.getAbsencesByStudent(eq(STUDENT_ID.toString()), eq(PARENT_ID), any(), any()))
                .thenReturn(Mono.just(List.of(yesterday, today, pending,
                        new AttendanceRecord(80L, STUDENT_ID.toString(), "Juan Pérez", "J", LocalDate.now(BUSINESS_ZONE), null, null),
                        absence(LocalDate.now(BUSINESS_ZONE).minusDays(4)))));
        when(repository.findPendingByAttendanceId(77L)).thenReturn(Mono.empty());
        when(repository.findPendingByAttendanceId(78L)).thenReturn(Mono.empty());
        when(repository.findPendingByAttendanceId(79L)).thenReturn(Mono.just(pendingRequest()));

        StepVerifier.create(service.listEligibleAbsences(PARENT_ID))
                .assertNext(items -> {
                    assertThat(items).extracting(item -> item.attendanceId()).containsExactly(78L, 77L);
                    assertThat(items.get(0).deadline()).isEqualTo(LocalDate.now(BUSINESS_ZONE).plusDays(2));
                }).verifyComplete();
    }

    @Test
    void createRejectsOtherParentAndOtherTenantBeforeCallingAttendance() {
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        STAFF_ID, "PARENT", SCHOOL.toString())));
        StepVerifier.create(service.create(PARENT_ID, command(), SCHOOL))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("identidad"))
                .verify();

        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        PARENT_ID, "PARENT", SCHOOL.toString())));
        StepVerifier.create(service.create(PARENT_ID, command(), UUID.randomUUID()))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("sede"))
                .verify();
        verify(attendanceClient, never()).getAttendance(any(), any(), any(), any());
    }

    @Test
    void createRejectsAttendanceForAnotherChildAndDuplicateRequests() {
        when(attendanceClient.getAttendance(eq(ATTENDANCE_ID), eq(PARENT_ID), any(), any()))
                .thenReturn(Mono.just(absence(LocalDate.now(BUSINESS_ZONE))));
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.empty());
        when(userServiceClient.getParentChildren(PARENT_ID)).thenReturn(Mono.just(List.of(UUID.randomUUID())));
        StepVerifier.create(service.create(PARENT_ID, command(), SCHOOL))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("no pertenece"))
                .verify();

        registeredChild();
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.just(pendingRequest()));
        StepVerifier.create(service.create(PARENT_ID, command(), SCHOOL))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("Ya existe"))
                .verify();
        verify(repository, never()).save(any());
    }

    @Test
    void createRejectsFutureAttendanceWithoutPersisting() {
        when(attendanceClient.getAttendance(eq(ATTENDANCE_ID), eq(PARENT_ID), any(), any()))
                .thenReturn(Mono.just(absence(LocalDate.now(BUSINESS_ZONE).plusDays(1))));
        when(repository.findPendingByAttendanceId(ATTENDANCE_ID)).thenReturn(Mono.empty());
        StepVerifier.create(service.create(PARENT_ID, command(), SCHOOL))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("futura"))
                .verify();
        verify(repository, never()).save(any());
    }

    @Test
    void listOwnJustificationsEnforcesTenantAndManagerSeesOnlyOwnSchool() {
        Justification own = pendingRequest();
        Justification otherSchool = pendingRequest();
        otherSchool.setTenantId(UUID.randomUUID());
        when(repository.findByParentId(PARENT_ID)).thenReturn(reactor.core.publisher.Flux.just(own, otherSchool));
        StepVerifier.create(service.listOwnJustifications(PARENT_ID))
                .assertNext(items -> assertThat(items).hasSize(1)).verifyComplete();
        when(repository.findPending(SCHOOL)).thenReturn(reactor.core.publisher.Flux.just(own));
        useStaffIdentity();
        StepVerifier.create(service.listPendingJustifications(otherSchool.getTenantId()))
                .assertNext(items -> assertThat(items).hasSize(1)).verifyComplete();
        verify(repository).findPending(SCHOOL);

        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        STAFF_ID, "PARENT", SCHOOL.toString())));
        StepVerifier.create(service.listPendingJustifications(SCHOOL))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("gestor"))
                .verify();
    }

    @Test
    void rejectSavesReasonAndNotifiesParentButNeverUpdatesAttendance() {
        useStaffIdentity();
        var pending = pendingRequest();
        when(repository.findById(pending.getId())).thenReturn(Mono.just(pending));
        when(repository.updateStatus(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(sendUseCase.send(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.reject(pending.getId(), STAFF_ID,
                        new RejectJustificationCommand("  Documento ilegible  ")))
                .assertNext(result -> assertThat(result.status()).isEqualTo(Justification.STATUS_REJECTED))
                .verifyComplete();
        assertThat(pending.getRejectionReason()).isEqualTo("Documento ilegible");
        var notice = ArgumentCaptor.forClass(SendNotificationCommand.class);
        verify(sendUseCase).send(notice.capture());
        assertThat(notice.getValue().getRecipientId()).isEqualTo(PARENT_ID);
        assertThat(notice.getValue().getMessage()).contains("Documento ilegible");
        verify(attendanceClient, never()).justify(anyLong(), anyString(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void rejectDoesNotExposeAnotherSchoolsRequestOrOverwriteProcessedRequest(CapturedOutput output) {
        useStaffIdentity();
        var pending = pendingRequest();
        pending.setTenantId(UUID.randomUUID());
        when(repository.findById(pending.getId())).thenReturn(Mono.just(pending));
        StepVerifier.create(service.reject(pending.getId(), STAFF_ID, new RejectJustificationCommand("Sin evidencia")))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("no encontrada"))
                .verify();
        pending.setTenantId(SCHOOL);
        pending.setStatus(Justification.STATUS_APPROVED);
        StepVerifier.create(service.reject(pending.getId(), STAFF_ID, new RejectJustificationCommand("Sin evidencia")))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("procesada"))
                .verify();
        verify(repository, never()).updateStatus(any());
        assertThat(output.getAll()).contains("Justification audit action=REJECT id=" + pending.getId()
                + " actor=" + STAFF_ID + " tenant=" + SCHOOL + " outcome=FAILED")
                .doesNotContain("Sin evidencia");
    }

    @Test
    void uploadEvidenceEnforcesContentSizeAndCallerIdentity() {
        StepVerifier.create(service.uploadEvidence(PARENT_ID, "proof.pdf", "application/pdf", new byte[0]))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("10 MB"))
                .verify();
        StepVerifier.create(service.uploadEvidence(PARENT_ID, "proof.pdf", "application/pdf", new byte[10 * 1024 * 1024 + 1]))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("10 MB"))
                .verify();
        byte[] proof = {1, 2, 3};
        StepVerifier.create(service.uploadEvidence(STAFF_ID, "proof.pdf", "application/pdf", proof))
                .expectErrorSatisfies(e -> assertThat(e).hasMessageContaining("identidad"))
                .verify();
        when(attendanceClient.uploadEvidence(eq("proof.pdf"), eq("application/pdf"), eq(proof),
                eq(PARENT_ID), eq("PARENT"), eq(SCHOOL.toString()))).thenReturn(Mono.just("evidence/123"));
        StepVerifier.create(service.uploadEvidence(PARENT_ID, "proof.pdf", "application/pdf", proof))
                .expectNext("evidence/123").verifyComplete();
        verify(attendanceClient, times(1)).uploadEvidence(any(), any(), any(), any(), any(), any());
    }
}
