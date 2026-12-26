package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.DashboardMetrics;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EngagementStats;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.DashboardMetricsResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EngagementStatsResponse;

@Component
public class DashboardRestMapper {
    public DashboardMetricsResponse toResponse(DashboardMetrics metrics) {
        return new DashboardMetricsResponse(metrics.totalInbox(), metrics.unreadCount(),
                metrics.sentThisWeek(), metrics.tenantId(), metrics.generatedAt().toString());
    }

    public EngagementStatsResponse toResponse(EngagementStats stats) {
        return new EngagementStatsResponse(stats.totalSent(), stats.totalRead(), stats.readRate(),
                stats.period(), stats.tenantId(), stats.from().toString(), stats.to().toString());
    }
}
