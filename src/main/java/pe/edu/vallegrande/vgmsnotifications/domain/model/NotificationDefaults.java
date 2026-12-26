package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.ZoneId;

public final class NotificationDefaults {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Lima");
    public static final String DEFAULT_PRIORITY = pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority.NORMAL.code();
    private NotificationDefaults() { }
}
