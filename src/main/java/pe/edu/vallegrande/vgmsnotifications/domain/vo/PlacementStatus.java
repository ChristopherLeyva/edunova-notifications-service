package pe.edu.vallegrande.vgmsnotifications.domain.vo;

/** Resultado de ubicar a un estudiante en su año, grado y sección vigentes. */
public enum PlacementStatus {
    AVAILABLE,
    UNAVAILABLE,
    NO_CURRENT_PERIOD,
    NOT_ENROLLED,
    AMBIGUOUS,
    UNCONFIRMED
}
