package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics.mapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics.dto.MetricDescriptor;

/** Maps metric contracts to registered Micrometer instruments. */
public final class MicrometerMetricMapper {
    private MicrometerMetricMapper() { }

    public static Counter toCounter(MetricDescriptor descriptor, MeterRegistry registry) {
        return Counter.builder(descriptor.name()).description(descriptor.description()).register(registry);
    }

    public static Gauge toGauge(MetricDescriptor descriptor, AtomicLong value, MeterRegistry registry) {
        return Gauge.builder(descriptor.name(), value, AtomicLong::get)
                .description(descriptor.description()).register(registry);
    }
}
