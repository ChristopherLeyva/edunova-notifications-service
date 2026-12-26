package pe.edu.vallegrande.vgmsnotifications.domain.exception;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;

public class BusinessException extends RuntimeException {
    private final FailureReason reason;

    public BusinessException(String message) {
        this(FailureReason.INVALID_INPUT, message);
    }

    public BusinessException(FailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public FailureReason reason() {
        return reason;
    }
}
