package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.IngestNotificationEventRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.EvidenceUploadResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.EventPayloadRestMapper;
import static org.assertj.core.api.Assertions.assertThat;

class EventPayloadRestContractTest {
    @Test
    void typedEventPreservesExternalNamesAndDomainValues() throws Exception {
        var json = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        var request = json.readValue("""
                {"eventType":"TARDINESS","sourceService":"attendance","payload":{
                "studentId":"12345678-1234-4234-8234-123456789abc","attendanceId":7,
                "date":"2026-11-30","status":"T","tenant_id":"12345678-1234-4234-8234-123456789abc"}}
                """, IngestNotificationEventRequest.class);
        var fields = EventPayloadRestMapper.toDomain(request.payload()).toFields();
        assertThat(fields).containsEntry("attendanceId", 7L).containsEntry("date", "2026-11-30")
                .containsEntry("status", "T").containsKey("tenant_id").doesNotContainKey("tenantIdentifier");
        assertThat(json.readTree(json.writeValueAsString(new EvidenceUploadResponse("https://example.test/evidence", "true"))))
                .isEqualTo(json.readTree("{\"url\":\"https://example.test/evidence\",\"success\":\"true\"}"));
    }
}
