package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort;
import io.micrometer.core.instrument.Counter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics.dto.MetricDescriptor;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics.mapper.MicrometerMetricMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

@Component
public class MicrometerMetricsClientAdapter implements NotificationMetricsClientPort {

    private final Counter sendCounter;
    private final Counter sendErrorCounter;
    private final AtomicLong queueDepth = new AtomicLong();

    public MicrometerMetricsClientAdapter(MeterRegistry meterRegistry) {
        MicrometerMetricMapper.toGauge(new MetricDescriptor("notification.queue.depth",
                "Pending notifications in the current retry batch (up to 50)"), queueDepth, meterRegistry);
        this.sendCounter = MicrometerMetricMapper.toCounter(new MetricDescriptor("notification.send.total",
                "Total de notificaciones enviadas"), meterRegistry);
        this.sendErrorCounter = MicrometerMetricMapper.toCounter(new MetricDescriptor("notification.send.errors",
                "Total de errores al enviar"), meterRegistry);
    }

    @Override
    public void recordSent() {
        sendCounter.increment();
    }

    @Override
    public void recordError() {
        sendErrorCounter.increment();
    }

    @Override
    public void recordQueueDepth(long pending) {
        queueDepth.set(pending);
    }
}
