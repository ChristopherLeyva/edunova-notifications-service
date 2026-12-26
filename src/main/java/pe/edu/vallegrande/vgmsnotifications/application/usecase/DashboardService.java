package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetDashboardUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.DashboardMetrics;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EngagementStats;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import java.time.LocalDate;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.DashboardPeriod;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

@Service
public class DashboardService implements GetDashboardUseCase {

    private final NotificationInboxRepositoryPort inboxRepo;
    private final NotificationHistoryRepositoryPort historyRepo;
    private final CallerClientPort caller;

    public DashboardService(NotificationInboxRepositoryPort inboxRepo,
                            NotificationHistoryRepositoryPort historyRepo, CallerClientPort caller) {
        this.inboxRepo = inboxRepo;
        this.historyRepo = historyRepo;
        this.caller = caller;
    }

    @Override
    public Mono<DashboardMetrics> getDashboardMetrics() {
        LocalDateTime todayEnd = LocalDateTime.of(LocalDate.now(BUSINESS_ZONE), LocalTime.MAX);
        LocalDateTime weekStart = LocalDateTime.of(DashboardPeriod.WEEK.startFrom(LocalDate.now(BUSINESS_ZONE)), LocalTime.MIN);

        return authorizedScope().flatMap(tenantId -> {
            Mono<Long> totalInbox = inboxRepo.countByTenantId(tenantId);
            Mono<Long> unreadCount = inboxRepo.countUnreadByTenantId(tenantId);
            Mono<Long> sentThisWeek = historyRepo.countByTenantIdAndDateRange(tenantId, weekStart, todayEnd);

            return Mono.zip(
                    totalInbox,
                    unreadCount,
                    sentThisWeek
            ).map(tuple -> new DashboardMetrics(tuple.getT1(), tuple.getT2(), tuple.getT3(),
                    tenantId, LocalDateTime.now(BUSINESS_ZONE)));
        });
    }

    @Override
    public Mono<EngagementStats> getEngagementStats(String period) {
        LocalDate[] range = parsePeriod(period);
        LocalDateTime from = LocalDateTime.of(range[0], LocalTime.MIN);
        LocalDateTime to = LocalDateTime.of(range[1], LocalTime.MAX);

        return authorizedScope().flatMap(tenantId -> {
            Mono<Long> sentMono = historyRepo.countByTenantIdAndDateRange(tenantId, from, to);
            Mono<Long> readMono = inboxRepo.countReadByTenantIdAndDateRange(tenantId, from, to);

            return Mono.zip(
                    sentMono,
                    readMono
            ).map(tuple -> {
                long sent = tuple.getT1();
                long read = tuple.getT2();
                return new EngagementStats(sent, read,
                        sent > 0 ? Math.round(read * (double) NotificationLimits.PERCENT / sent) : 0,
                        period, tenantId, range[0], range[1]);
            });
        });
    }

    @Override
    public Mono<EngagementStats> getTrends(String period) {
        return getEngagementStats(period);
    }

    private Mono<UUID> authorizedScope() {
        return caller.resolveWithTenant().flatMap(actor -> {
            if (actor.role() == null
                    || !(actor.isGlobalAdmin() || UserRole.parse(actor.role()).map(value -> java.util.EnumSet.of(UserRole.DIRECTOR, UserRole.COORDINATOR, UserRole.SECRETARY, UserRole.DEVELOPER).contains(value)).orElse(false))
                    || !actor.hasTenant()) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere un gestor con sede"));
            }
            try {
                return Mono.just(UUID.fromString(actor.tenantId()));
            } catch (IllegalArgumentException error) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere una sede válida"));
            }
        }).switchIfEmpty(Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere un gestor con sede")));
    }

    private LocalDate[] parsePeriod(String period) {
        LocalDate end = LocalDate.now(BUSINESS_ZONE);
        DashboardPeriod window = DashboardPeriod.parse(period == null ? null : period.toLowerCase(java.util.Locale.ROOT));
        return new LocalDate[]{window.startFrom(end), end};
    }
}
