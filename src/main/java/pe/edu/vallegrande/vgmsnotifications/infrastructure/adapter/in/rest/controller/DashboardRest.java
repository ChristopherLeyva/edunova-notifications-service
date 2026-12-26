package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetDashboardUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.DashboardMetricsResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EngagementStatsResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.DashboardRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/dashboard")
public class DashboardRest {

    private final GetDashboardUseCase dashboardUseCase;
    private final DashboardRestMapper mapper;
    private final NotificationsAccessPolicy accessPolicy;

    public DashboardRest(GetDashboardUseCase dashboardUseCase, DashboardRestMapper mapper,
                         NotificationsAccessPolicy accessPolicy) {
        this.dashboardUseCase = dashboardUseCase;
        this.mapper = mapper;
        this.accessPolicy = accessPolicy;
    }

    @Operation(summary = "Get dashboard")
    @GetMapping
    public Mono<DashboardMetricsResponse> getDashboard(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId) {
        return accessPolicy.requireManager()
                .then(dashboardUseCase.getDashboardMetrics().map(mapper::toResponse));
    }

    @Operation(summary = "Get engagement")
    @GetMapping("/engagement")
    public Mono<EngagementStatsResponse> getEngagement(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestParam(defaultValue = "week") @Pattern(regexp = "(?i:today|week|month|quarter)") String period) {
        return accessPolicy.requireManager()
                .then(dashboardUseCase.getEngagementStats(period).map(mapper::toResponse));
    }

    @Operation(summary = "Get trends")
    @GetMapping("/trends")
    public Mono<EngagementStatsResponse> getTrends(
            @RequestHeader(value = "X-Tenant-Id", required = false) @ValidUuid UUID tenantId,
            @RequestParam(defaultValue = "week") @Pattern(regexp = "(?i:today|week|month|quarter)") String period) {
        return accessPolicy.requireManager()
                .then(dashboardUseCase.getTrends(period).map(mapper::toResponse));
    }
}
