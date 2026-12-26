package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.command.CreateJustificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.EligibleAbsenceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.JustificationResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.RejectJustificationCommand;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

public interface ManageJustificationUseCase {

    /** Faltas recientes (F) de los hijos del padre aún justificables (máx. 2 días). */
    Mono<List<EligibleAbsenceResult>> listEligibleAbsences(UUID parentId);

    Mono<JustificationResult> create(UUID parentId, CreateJustificationCommand request, UUID tenantId);

    default Mono<List<JustificationResult>> listOwnJustifications(UUID parentId) {
        return listOwnJustifications(parentId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }
    Mono<List<JustificationResult>> listOwnJustifications(UUID parentId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window);

    default Mono<List<JustificationResult>> listPendingJustifications(UUID tenantId) {
        return listPendingJustifications(tenantId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }
    Mono<List<JustificationResult>> listPendingJustifications(UUID tenantId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window);

    Mono<JustificationResult> approve(UUID id, UUID staffUserId);

    Mono<JustificationResult> reject(UUID id, UUID staffUserId, RejectJustificationCommand request);

    /** Proxy de la subida de evidencia al endpoint existente de attendance. */
    Mono<String> uploadEvidence(UUID actorUserId, String filename, String contentType, byte[] content);
}
