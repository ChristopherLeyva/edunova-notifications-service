package pe.edu.vallegrande.vgmsnotifications.domain.model;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

public final class EvidencePolicy {
    public static final int MAX_MEGABYTES = 10;
    public static final int MAX_FILENAME_LENGTH = 255;
    public static final int MAX_BYTES = MAX_MEGABYTES * 1024 * 1024;
    private EvidencePolicy() { }

    public static void validate(byte[] content) {
        if (content == null || content.length == 0 || content.length > MAX_BYTES) {
            throw new BusinessException("La evidencia debe contener datos y no superar " + MAX_MEGABYTES + " MB");
        }
    }
}
