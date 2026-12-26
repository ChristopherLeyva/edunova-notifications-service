package pe.edu.vallegrande.vgmsnotifications.domain.model.command;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_BROADCAST_RECIPIENTS;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_IDEMPOTENCY_KEY_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_MESSAGE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TITLE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_TYPE_LENGTH;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.NOTIFICATION_TYPE_PATTERN;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority;

/** Contenido validado y normalizado de un comunicado, antes de resolver sede y audiencia. */
public record BroadcastDraft(List<UUID> recipients, String notificationType, String title,
                             String message, String priority, String idempotencyKey) {

    private static final Pattern NOTIFICATION_TYPE = Pattern.compile(NOTIFICATION_TYPE_PATTERN);

    public static BroadcastDraft of(List<UUID> recipientIds, String notificationType, String title,
                                    String message, String priority, String idempotencyKey) {
        requireRecipients(recipientIds);
        requireContent(notificationType, message, priority, idempotencyKey);
        String effectiveTitle = normalizeTitle(title, notificationType);
        if (effectiveTitle.length() > MAX_TITLE_LENGTH) {
            throw invalid("El título no puede superar " + MAX_TITLE_LENGTH + " caracteres");
        }
        String effectivePriority = priority != null ? priority : NotificationPriority.NORMAL.code();
        return new BroadcastDraft(recipientIds.stream().distinct().toList(), notificationType, effectiveTitle,
                message, effectivePriority, idempotencyKey);
    }

    /** Sin título propio, el aviso se titula con su tipo. */
    public static String normalizeTitle(String title, String notificationType) {
        return title != null && !title.isBlank() ? title.trim() : notificationType;
    }

    private static void requireRecipients(List<UUID> recipientIds) {
        if (recipientIds == null) throw invalid("Indique los destinatarios del aviso");
        if (recipientIds.isEmpty() || recipientIds.size() > MAX_BROADCAST_RECIPIENTS
                || recipientIds.stream().anyMatch(Objects::isNull)) {
            throw invalid("Indique entre 1 y " + MAX_BROADCAST_RECIPIENTS + " destinatarios válidos");
        }
    }

    private static void requireContent(String notificationType, String message, String priority, String idempotencyKey) {
        if (notificationType == null || !NOTIFICATION_TYPE.matcher(notificationType).matches()) {
            throw invalid("El tipo de aviso es obligatorio (letras, números, guion o guion bajo; máximo "
                    + MAX_TYPE_LENGTH + ")");
        }
        if (message == null || message.isBlank()) throw invalid("El mensaje es obligatorio");
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw invalid("El mensaje no puede superar " + MAX_MESSAGE_LENGTH + " caracteres");
        }
        if (priority != null && !NotificationPriority.isCanonical(priority)) {
            throw invalid("La prioridad debe ser normal o urgente");
        }
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH)) {
            throw invalid("La clave de idempotencia debe tener entre 1 y " + MAX_IDEMPOTENCY_KEY_LENGTH + " caracteres");
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(message);
    }
}
