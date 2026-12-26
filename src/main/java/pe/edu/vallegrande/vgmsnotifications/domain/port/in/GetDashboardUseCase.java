package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.domain.model.DashboardMetrics;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EngagementStats;

public interface GetDashboardUseCase {
    Mono<DashboardMetrics> getDashboardMetrics();
    Mono<EngagementStats> getEngagementStats(String period);
    Mono<EngagementStats> getTrends(String period);
}
