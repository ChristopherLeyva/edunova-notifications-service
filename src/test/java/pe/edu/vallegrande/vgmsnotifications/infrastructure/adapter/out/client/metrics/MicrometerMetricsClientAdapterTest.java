package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerMetricsClientAdapterTest {

    @Test
    void recordsSentErrorsAndCurrentQueueDepthWithStableMeterNames() {
        var registry = new SimpleMeterRegistry();
        var metrics = new MicrometerMetricsClientAdapter(registry);
        metrics.recordSent();
        metrics.recordSent();
        metrics.recordError();
        metrics.recordQueueDepth(11);
        assertThat(registry.get("notification.send.total").counter().count()).isEqualTo(2);
        assertThat(registry.get("notification.send.errors").counter().count()).isEqualTo(1);
        assertThat(registry.get("notification.queue.depth").gauge().value()).isEqualTo(11);
        metrics.recordQueueDepth(0);
        assertThat(registry.get("notification.queue.depth").gauge().value()).isZero();
    }
}
