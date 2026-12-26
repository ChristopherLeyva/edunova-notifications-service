package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BroadcastCreationTest {
    @Test
    void factoryRequiresOwnershipAndBusinessFields() {
        UUID sender = UUID.randomUUID(), tenant = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();
        assertThrows(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class, () -> BroadcastMessage.create(null, "DIRECTOR", "ALL", "general", 2, tenant, now));
        assertThrows(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class, () -> BroadcastMessage.create(sender, "", "ALL", "general", 2, tenant, now));
        assertThrows(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class, () -> BroadcastMessage.create(sender, "DIRECTOR", "invalid", "general", 2, tenant, now));
        assertThrows(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class, () -> BroadcastMessage.create(sender, "DIRECTOR", "ALL", "general", -1, tenant, now));
        assertThrows(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class, () -> BroadcastMessage.create(sender, "DIRECTOR", "ALL", "general", 2, null, now));
        var message = BroadcastMessage.create(sender, "DIRECTOR", "ALL", "general", 2, tenant, now);
        assertEquals(tenant, message.getTenantId());
        assertEquals(DeliveryStatus.PENDING.name(), message.getStatus());
    }
}
