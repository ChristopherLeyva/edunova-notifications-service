package pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom;

/** Multipart decoding exceeded its bounded memory budget, before business processing. */
public final class EvidenceReadLimitException extends RuntimeException {
    public EvidenceReadLimitException(Throwable cause) { super("Evidence input exceeded the decoding limit", cause); }
}
