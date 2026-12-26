package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.DashboardMetrics;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EngagementStats;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DashboardRestMapperTest {

    @Test
    void dashboardResponseKeepsTheSchoolAndObservationTime() {
        UUID school = UUID.randomUUID();
        LocalDateTime generated = LocalDateTime.of(2026, 10, 22, 14, 30);
        var response = new DashboardRestMapper().toResponse(new DashboardMetrics(50, 3, 10, school, generated));
        assertThat(response.tenantId()).isEqualTo(school);
        assertThat(response.unreadCount()).isEqualTo(3);
        assertThat(response.generatedAt()).isEqualTo(generated.toString());
    }

    @Test
    void engagementResponseKeepsThePeriodAndRates() {
        UUID school = UUID.randomUUID();
        var response = new DashboardRestMapper().toResponse(new EngagementStats(20, 15, 75,
                "weekly", school, LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 22)));
        assertThat(response.tenantId()).isEqualTo(school);
        assertThat(response.readRate()).isEqualTo(75);
        assertThat(response.from()).isEqualTo("2026-10-15");
        assertThat(response.to()).isEqualTo("2026-10-22");
    }
}
