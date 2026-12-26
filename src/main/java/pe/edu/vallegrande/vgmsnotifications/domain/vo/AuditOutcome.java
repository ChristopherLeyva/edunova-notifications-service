package pe.edu.vallegrande.vgmsnotifications.domain.vo;

/** Resultado registrado en la auditoría de una operación. */
public enum AuditOutcome {
    /** La operación terminó bien. */
    SUCCESS,
    /** La operación terminó con error. */
    FAILED,
    /** La suscripción se canceló antes de terminar. */
    CANCELLED,
    /** No había nada que hacer (por ejemplo, el elemento ya estaba procesado). */
    SKIPPED
}
