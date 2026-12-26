package pe.edu.vallegrande.vgmsnotifications.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.application.dto.request.BroadcastSendRequest;
import pe.edu.vallegrande.vgmsnotifications.application.mapper.BroadcastResultMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import static org.junit.jupiter.api.Assertions.*;

class BroadcastContractTest {
    @Test void requestPreservesWireNamesAndRejectsNilIdentifiers() throws Exception {
        ObjectMapper json = new ObjectMapper();
        BroadcastSendRequest request = json.readValue("""
                {"destinatariosIds":["00000000-0000-0000-0000-000000000000"],
                 "senderUserId":"00000000-0000-0000-0000-000000000000",
                 "tipo":"comunicado","mensaje":"Aviso"}
                """, BroadcastSendRequest.class);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validate(request).isEmpty());
            request.setSenderUserId(UUID.randomUUID());
            request.setRecipientIds(List.of(UUID.randomUUID()));
            assertTrue(factory.getValidator().validate(request).isEmpty());
        }
        var tree = json.valueToTree(request);
        assertTrue(tree.has("destinatariosIds"));
        assertTrue(tree.has("tipo"));
        assertFalse(tree.has("identifiersValid"));
    }

    @Test void resultPreservesThePersistedAuditAndExternalTypeName() {
        BroadcastMessage audit = BroadcastMessage.create(java.util.UUID.randomUUID(), "DIRECTOR", "CUSTOM", "general", 0,
                java.util.UUID.randomUUID(), java.time.LocalDateTime.now());
        audit.setId(UUID.randomUUID());
        audit.setNotificationType("comunicado");
        audit.markSent(null, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        var result = BroadcastResultMapper.toResponse(audit);
        assertEquals(audit.getId(), result.getId());
        assertEquals("SENT", result.getStatus());
        assertEquals(0, result.getRecipientCount());
        assertEquals("comunicado", new ObjectMapper().findAndRegisterModules().valueToTree(result).get("tipo").asText());
    }
}
