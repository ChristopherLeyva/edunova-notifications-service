package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationHistoryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.PageResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface SendNotificationUseCase {

    Mono<NotificationDeliveryResult> send(SendNotificationCommand request);
    Mono<PageResult<NotificationHistoryResult>> getHistory(UUID recipientId, int page, int size);
    /**
     * Historial global. Recibe el rol y la SEDE porque la decision de que alcance tiene
     * no puede deducirse de una sede nula: null significa tanto "soy ADMIN" como "no se
     * pudo resolver la sede", y antes ambas cosas devolvian el historial entero.
     */
    Mono<PageResult<NotificationHistoryResult>> getAllHistory(int page, int size, UUID tenantId, String role);

    /** Igual, tomando la sede del contexto de la peticion cuando el llamador no la pasa. */
    Mono<PageResult<NotificationHistoryResult>> getAllHistory(int page, int size, String role);
}
