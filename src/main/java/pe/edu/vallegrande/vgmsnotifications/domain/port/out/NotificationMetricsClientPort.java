package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

/** Contadores de observabilidad del envío; la métrica concreta vive en infrastructure. */
public interface NotificationMetricsClientPort {

    void recordSent();

    void recordError();

    void recordQueueDepth(long pending);
}
