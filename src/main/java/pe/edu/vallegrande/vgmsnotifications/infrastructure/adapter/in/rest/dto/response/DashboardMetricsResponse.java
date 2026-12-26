package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.UUID;

public record DashboardMetricsResponse(long totalInbox, long unreadCount, long sentThisWeek,
        UUID tenantId, String generatedAt) {
}
