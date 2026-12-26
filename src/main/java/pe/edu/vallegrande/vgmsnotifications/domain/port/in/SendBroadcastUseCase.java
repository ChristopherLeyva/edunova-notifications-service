package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

public interface SendBroadcastUseCase {
    Mono<BroadcastMessage> sendBroadcast(List<UUID> recipientIds, String notificationType, String title,
                                             String message, String priority, UUID requestedSenderId,
                                         String segmentType, Caller actor, String idempotencyKey,
                                         Integer gradeId, Integer sectionId);
    Mono<List<UUID>> getRecipients(String segmentType, Integer gradeId, Integer sectionId);
}
