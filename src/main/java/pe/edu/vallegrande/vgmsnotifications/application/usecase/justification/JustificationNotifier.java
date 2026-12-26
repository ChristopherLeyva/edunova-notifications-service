package pe.edu.vallegrande.vgmsnotifications.application.usecase.justification;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.support.NotificationConversationNames;
import java.util.UUID;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationChannel;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Avisos de una justificación: al personal cuando se pide y al apoderado cuando se rechaza. */
public class JustificationNotifier {

    private static final String REQUEST_TYPE = "justificacion_solicitud";
    private static final String REJECTION_TYPE = "justificacion_rechazada";
    private static final String UNKNOWN_PARENT = "Un apoderado";
    private static final String UNKNOWN_STUDENT = "su hijo";

    private final UserClientPort users;
    private final SendNotificationUseCase sendUseCase;
    private final Logger log;

    public JustificationNotifier(UserClientPort users, SendNotificationUseCase sendUseCase, Logger log) {
        this.users = users;
        this.sendUseCase = sendUseCase;
        this.log = log;
    }

    /** Un fallo del aviso no deshace la solicitud: queda registrado en el log. */
    public Mono<Void> notifyStaff(Justification justification) {
        return parentDisplayName(justification.getParentId())
                .flatMap(parentName -> users.getManagementStaff()
                        .flatMapMany(Flux::fromIterable)
                        .filter(staffId -> !justification.getParentId().equals(staffId))
                        .concatMap(staff -> sendUseCase.send(staffMessage(justification, staff, parentName)))
                        .then())
                .doOnSuccess(ignored -> log.info("Solicitud {} notificada al personal", justification.getId()))
                .doOnError(error -> log.warn("Solicitud {} guardada pero sin aviso al personal errorType={}",
                        justification.getId(), error.getClass().getSimpleName()));
    }

    public Mono<Void> notifyRejection(Justification justification) {
        SendNotificationCommand request = baseMessage(justification, justification.getParentId(), REJECTION_TYPE,
                "Justificación rechazada de " + studentName(justification), "just-rej-" + justification.getId());
        request.setMessage("La solicitud de justificación de la falta del " + justification.getAbsenceDate()
                + " de " + studentName(justification) + " fue rechazada. Motivo: " + justification.getRejectionReason());
        return sendUseCase.send(request).then()
                .doOnError(error -> log.error("Rechazo {} guardado pero sin aviso al apoderado errorType={}",
                        justification.getId(), error.getClass().getSimpleName()));
    }

    private Mono<String> parentDisplayName(UUID parentId) {
        return users.getUser(parentId)
                .map(user -> {
                    String name = join(user.firstName(), user.lastName());
                    return name.isBlank() ? UNKNOWN_PARENT : name;
                })
                // Solo el nombre visible degrada a un texto genérico si vg-ms-user no responde.
                .onErrorResume(NotificationConversationNames::isDependencyFailure, error -> {
                    log.warn("No se pudo resolver el nombre del apoderado errorType={}", error.getClass().getSimpleName());
                    return Mono.just(UNKNOWN_PARENT);
                })
                .defaultIfEmpty(UNKNOWN_PARENT);
    }

    /** Con título explícito: sin él, la bandeja mostraría el código del tipo en lugar de una frase. */
    private SendNotificationCommand staffMessage(Justification justification, UUID staffId, String parentName) {
        SendNotificationCommand request = baseMessage(justification, staffId, REQUEST_TYPE,
                "Solicitud de justificación de " + studentName(justification),
                "just-req-" + justification.getId() + "-" + staffId);
        request.setMessage(parentName + " pidió justificar la falta del " + justification.getAbsenceDate()
                + " de " + studentName(justification) + ". Revisa la solicitud en la app.");
        return request;
    }

    private static SendNotificationCommand baseMessage(Justification justification, UUID recipient, String type,
                                                       String title, String idempotencyKey) {
        SendNotificationCommand request = new SendNotificationCommand();
        request.setRecipientId(recipient);
        request.setStudentId(justification.getStudentId());
        request.setNotificationType(type);
        request.setTitle(title);
        request.setChannel(NotificationChannel.BOTH.code());
        request.setPriority(NotificationPriority.NORMAL.code());
        request.setIdempotencyKey(idempotencyKey);
        return request;
    }

    private static String studentName(Justification justification) {
        return justification.getStudentName() != null && !justification.getStudentName().isBlank()
                ? justification.getStudentName() : UNKNOWN_STUDENT;
    }

    private static String join(Object first, Object last) {
        String given = first != null ? String.valueOf(first).trim() : "";
        String family = last != null ? String.valueOf(last).trim() : "";
        return (given + " " + family).trim();
    }
}
