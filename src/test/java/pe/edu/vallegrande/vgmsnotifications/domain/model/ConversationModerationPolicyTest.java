package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConversationModerationPolicyTest {
    @Test void technicalAndSchoolStaffRolesDoNotInheritModeration() {
        UUID actor = UUID.randomUUID();
        Conversation conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        for (String role : new String[]{"COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY", "PARENT"}) {
            assertFalse(ConversationAccessPolicy.canManage(actor, role, conversation), role);
        }
        assertTrue(ConversationAccessPolicy.canManage(actor, "ADMIN", conversation));
        assertTrue(ConversationAccessPolicy.canManage(actor, "DIRECTOR", conversation));
    }
}
