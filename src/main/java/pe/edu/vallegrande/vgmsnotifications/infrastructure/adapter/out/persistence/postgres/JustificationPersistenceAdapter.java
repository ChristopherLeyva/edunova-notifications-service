package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.JustificationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;

@Component
public class JustificationPersistenceAdapter implements JustificationRepositoryPort {

    private final DatabaseClient databaseClient;

    public JustificationPersistenceAdapter(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, String name, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(name, valueType) : spec.bind(name, valueToBind);
    }

    @Override
    public Mono<Justification> save(Justification request) {
        UUID id = request.getId() != null ? request.getId() : UUID.randomUUID();
        request.setId(id);
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql("""
                        INSERT INTO justification_requests
                        (id, attendance_id, student_id, student_name, parent_id, absence_date,
                         note, photo_url, status, rejection_reason, approved_by, approved_at,
                         tenant_id, created_at, updated_at)
                        VALUES
                        (:id, :attendanceId, :studentId, :studentNombre, :parentId, :fechaFalta,
                         :note, :photoUrl, :status, :rejectionReason, :approvedBy, :approvedAt,
                         :tenantId, :createdAt, :updatedAt)
                        RETURNING *
                        """)
                .bind("id", id)
                .bind("attendanceId", request.getAttendanceId())
                .bind("studentId", request.getStudentId())
                .bind("parentId", request.getParentId())
                .bind("fechaFalta", request.getAbsenceDate())
                .bind("note", request.getNote())
                .bind("photoUrl", request.getEvidenceUrl())
                .bind("status", request.getStatus())
                .bind("createdAt", request.getCreatedAt())
                .bind("updatedAt", request.getUpdatedAt());
        spec = bindNullable(spec, "studentNombre", request.getStudentName(), String.class);
        spec = bindNullable(spec, "rejectionReason", request.getRejectionReason(), String.class);
        spec = bindNullable(spec, "approvedBy", request.getApprovedBy(), java.util.UUID.class);
        spec = bindNullable(spec, "approvedAt", request.getApprovedAt(), LocalDateTime.class);
        spec = bindNullable(spec, "tenantId", request.getTenantId(), java.util.UUID.class);
        return spec.map((row, meta) -> mapRow(row)).one();
    }

    @Override
    public Mono<Justification> findById(UUID id) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> databaseClient.sql("SELECT * FROM justification_requests WHERE id = :id AND tenant_id = :verifiedTenant")
                .bind("id", id)
                .bind("verifiedTenant", tenant).map((row, meta) -> mapRow(row))
                .one());
    }

    @Override
    public Mono<Justification> findPendingByAttendanceId(Long attendanceId) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> databaseClient.sql("""
                        SELECT * FROM justification_requests
                        WHERE tenant_id = :verifiedTenant AND attendance_id = :attendanceId AND status = 'PENDIENTE'
                        """)
                .bind("attendanceId", attendanceId)
                .bind("verifiedTenant", tenant).map((row, meta) -> mapRow(row))
                .one());
    }

    @Override
    public Flux<Justification> findByParentId(UUID parentId) {
        return RequestTenant.requireCurrentTenantId().flatMapMany(tenant -> databaseClient.sql("""
                        SELECT * FROM justification_requests
                        WHERE tenant_id = :verifiedTenant AND parent_id = :parentId
                        ORDER BY created_at DESC
                        """)
                .bind("parentId", parentId)
                .bind("verifiedTenant", tenant).map((row, meta) -> mapRow(row))
                .all());
    }

    @Override
    public Flux<Justification> findPending(UUID tenantId) {
        if (tenantId == null) {
            return Flux.error(new org.springframework.security.access.AccessDeniedException("Seleccione una institución"));
        }
        return databaseClient.sql("""
                        SELECT * FROM justification_requests
                        WHERE status = 'PENDIENTE' AND tenant_id = :tenantId
                        ORDER BY created_at ASC
                        """)
                .bind("tenantId", tenantId)
                .map((row, meta) -> mapRow(row))
                .all();
    }

    @Override
    public Mono<Justification> updateStatus(Justification request) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> {
            DatabaseClient.GenericExecuteSpec spec = databaseClient.sql("""
                            UPDATE justification_requests
                            SET status = :status,
                                rejection_reason = :rejectionReason,
                                approved_by = :approvedBy,
                                approved_at = :approvedAt,
                                updated_at = :updatedAt
                            WHERE tenant_id = :verifiedTenant AND id = :id AND status = 'PENDIENTE'
                            RETURNING *
                            """)
                    .bind("id", request.getId())
                    .bind("status", request.getStatus())
                    .bind("updatedAt", request.getUpdatedAt());
            spec = bindNullable(spec, "rejectionReason", request.getRejectionReason(), String.class);
            spec = bindNullable(spec, "approvedBy", request.getApprovedBy(), UUID.class);
            spec = bindNullable(spec, "approvedAt", request.getApprovedAt(), LocalDateTime.class);
            return spec.bind("verifiedTenant", tenant).map((row, meta) -> mapRow(row)).one();
        });
    }

    @Override
    public Mono<Justification> revertApproval(UUID id) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> databaseClient.sql("""
                        UPDATE justification_requests
                        SET status = 'PENDIENTE',
                            rejection_reason = NULL,
                            approved_by = NULL,
                            approved_at = NULL,
                            updated_at = :updatedAt
                        WHERE tenant_id = :verifiedTenant AND id = :id AND status IN ('APROBADA', 'RECHAZADA')
                        RETURNING *
                        """)
                .bind("id", id)
                .bind("updatedAt", LocalDateTime.now(BUSINESS_ZONE))
                .bind("verifiedTenant", tenant).map((row, meta) -> mapRow(row))
                .one());
    }

    private Justification mapRow(Row row) {
        return new Justification(row.get("id", UUID.class), row.get("attendance_id", Long.class),
                row.get("student_id", UUID.class), row.get("student_name", String.class), row.get("parent_id", UUID.class),
                row.get("absence_date", LocalDate.class), row.get("note", String.class), row.get("photo_url", String.class),
                row.get("status", String.class), row.get("rejection_reason", String.class), row.get("approved_by", UUID.class),
                row.get("approved_at", LocalDateTime.class), row.get("tenant_id", UUID.class),
                row.get("created_at", LocalDateTime.class), row.get("updated_at", LocalDateTime.class));
    }
}
