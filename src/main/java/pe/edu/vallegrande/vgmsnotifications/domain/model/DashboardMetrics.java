package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

public record DashboardMetrics(long totalInbox, long unreadCount, long sentThisWeek,
        UUID tenantId, LocalDateTime generatedAt) {
}
