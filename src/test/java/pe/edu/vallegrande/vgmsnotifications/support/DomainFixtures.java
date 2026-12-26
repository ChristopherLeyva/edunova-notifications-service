package pe.edu.vallegrande.vgmsnotifications.support;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;

public final class DomainFixtures {
    private DomainFixtures() {}
    public static Conversation conversation() {
        UUID creator = UUID.randomUUID();
        return Conversation.create("Conversation", "direct", creator, List.of(creator), UUID.randomUUID(), LocalDateTime.now());
    }
    public static Justification justification() {
        return Justification.request(UUID.randomUUID(), 1L, UUID.randomUUID(), "Student", UUID.randomUUID(),
                LocalDate.now(), "Reason", "https://example.test/evidence", UUID.randomUUID(), LocalDateTime.now());
    }
}
