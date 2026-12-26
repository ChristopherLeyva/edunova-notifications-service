package pe.edu.vallegrande.vgmsnotifications.domain.model;

/** Límites de contenido de un aviso, compartidos por la API, los casos de uso y el dominio. */
public final class NotificationLimits {
    public static final int MAX_TYPE_LENGTH = 50;
    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_MESSAGE_LENGTH = 5000;
    public static final int MAX_BROADCAST_RECIPIENTS = 500;
    public static final int MAX_SEGMENT_LENGTH = 50;
    public static final int MAX_RENDERED_TITLE_LENGTH = 500;
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;
    public static final String IDEMPOTENCY_KEY_PATTERN = "[A-Za-z0-9._:-]{1," + MAX_IDEMPOTENCY_KEY_LENGTH + "}";
    /** Tipo de evento o de envío individual: empieza con letra. */
    public static final String TYPE_IDENTIFIER_PATTERN = "[A-Za-z][A-Za-z0-9_-]{0," + (MAX_TYPE_LENGTH - 1) + "}";
    public static final int MAX_SOURCE_SERVICE_LENGTH = 30;
    /** Servicio que origina un evento: minúsculas, dígitos y guiones. */
    public static final String SOURCE_SERVICE_PATTERN = "[a-z][a-z0-9-]{0," + (MAX_SOURCE_SERVICE_LENGTH - 1) + "}";
    public static final String NOTIFICATION_TYPE_PATTERN = "[\\p{L}\\p{N}_-]{1," + MAX_TYPE_LENGTH + "}";
    public static final String CORRELATION_ID_PATTERN = "[A-Za-z0-9_-]{1,64}";
    public static final int PERCENT = 100;

    /** Clave de idempotencia con caracteres seguros y longitud acotada. */
    public static boolean isIdempotencyKey(String value) {
        return value != null && value.matches(IDEMPOTENCY_KEY_PATTERN);
    }

    private NotificationLimits() { }
}
