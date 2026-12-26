package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.assertj.core.api.Assertions.assertThat;

class TemporalConversionsTest {
    @Test
    void readsTheSameInstantIndependentlyOfTheDatabaseOffset() {
        var instant = Instant.parse("2026-11-24T02:00:00Z");
        var expected = LocalDateTime.of(2026,11,23,21,0);
        assertThat(ReactiveDatabaseConfig.LimaTimeReader.INSTANCE.convert(instant.atOffset(ZoneOffset.UTC))).isEqualTo(expected);
        assertThat(ReactiveDatabaseConfig.LimaTimeReader.INSTANCE.convert(instant.atOffset(ZoneOffset.ofHours(9)))).isEqualTo(expected);
        assertThat(ReactiveDatabaseConfig.LimaTimeWriter.INSTANCE.convert(expected).toInstant()).isEqualTo(instant);
    }
}
