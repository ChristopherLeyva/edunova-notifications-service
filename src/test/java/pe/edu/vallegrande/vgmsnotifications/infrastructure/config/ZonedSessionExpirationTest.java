package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileSessionEntity;
class ZonedSessionExpirationTest {
 @Test void expirationDoesNotDependOnHostTimeZone() {
  TimeZone original = TimeZone.getDefault();
  try {
   TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"));
   MobileSessionEntity session = new MobileSessionEntity();
   session.setExpiresAt(LocalDateTime.now(ZoneId.of("America/Lima")).minusMinutes(5));
   assertTrue(session.isExpired());
   session.setExpiresAt(LocalDateTime.now(ZoneId.of("America/Lima")).plusMinutes(5));
   assertFalse(session.isExpired());
  } finally { TimeZone.setDefault(original); }
 }
}
