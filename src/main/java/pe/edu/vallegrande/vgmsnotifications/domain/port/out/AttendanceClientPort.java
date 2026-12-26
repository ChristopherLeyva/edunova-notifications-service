package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;
import java.time.LocalDate;

/**
 * Cliente hacia vg-ms-attendance usando SOLO su API existente
 * (GET /api/attendance/{id}, GET /student/{id}, PUT /{id}, POST /upload)
 * con los headers de confianza interna que su GatewayTrustWebFilter acepta.
 */
public interface AttendanceClientPort {

    /**
     * Rol y sede con los que el SERVICIO DE ENTRADA se presenta ante attendance.
     * Antes el cliente fijaba "SECRETARY" en las cuatro llamadas, de modo que un
     * apoderado que pedia faltas de su hijo consultaba con nivel de secretaria y
     * ademas sin sede, por lo que attendance no podia acotar a un colegio. El rol
     * lo decide quien entra, no el cliente saliente.
     */

    Mono<AttendanceRecord> getAttendance(Long id, UUID actorUserId, String actorRole, String tenantId);

    Mono<List<AttendanceRecord>> getAbsencesByStudent(String studentId, UUID actorUserId, String actorRole, String tenantId);

    Mono<StudentAttendanceResult> getStudentSummary(
            UUID studentId, LocalDate startDate, LocalDate endDate,
            UUID actorUserId, String actorRole, String tenantId);

    /** Aplica F → J con nota, evidencia y motivo de cambio (auditoría en attendance). */
    Mono<Void> justify(Long attendanceId, String note, String evidenceUrl, String reason, UUID actorUserId, String actorRole, String tenantId);

    /** Sube la evidencia al endpoint existente de attendance y devuelve la URL. */
    Mono<String> uploadEvidence(String filename, String contentType, byte[] content, UUID actorUserId, String actorRole, String tenantId);
}
