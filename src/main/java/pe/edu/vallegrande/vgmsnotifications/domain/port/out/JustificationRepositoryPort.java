package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface JustificationRepositoryPort {

    Mono<Justification> save(Justification request);

    Mono<Justification> findById(UUID id);

    Mono<Justification> findPendingByAttendanceId(Long attendanceId);

    Flux<Justification> findByParentId(UUID parentId);

    /** tenantId null → todas las sedes (ADMIN sin sede). */
    Flux<Justification> findPending(UUID tenantId);

    /** Solo aplica si la solicitud sigue PENDIENTE (guarda contra doble procesamiento). */
    Mono<Justification> updateStatus(Justification request);

    /** Compensación: devuelve a PENDIENTE si attendance no pudo aplicar el cambio. */
    Mono<Justification> revertApproval(UUID id);
}
