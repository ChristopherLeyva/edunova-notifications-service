package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDate;
import java.time.ZoneId;

public record AttendanceDateRange(LocalDate startDate, LocalDate endDate) {
    private static final ZoneId SCHOOL_ZONE = BUSINESS_ZONE;

    public boolean isValid() {
        return startDate != null && endDate != null
                && !startDate.isAfter(endDate)
                && !endDate.isAfter(LocalDate.now(SCHOOL_ZONE))
                && !startDate.plusYears(1).isBefore(endDate);
    }
}
