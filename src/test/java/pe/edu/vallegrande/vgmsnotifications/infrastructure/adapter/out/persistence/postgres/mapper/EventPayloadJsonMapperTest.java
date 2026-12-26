package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventPayloadJsonMapperTest {

    @Test
    void nullAndEmptyPayloadsBecomeEmptyJsonObjects() {
        var adapter = new EventPayloadJsonMapper(new ObjectMapper());
        assertThat(adapter.toJson(null)).isEqualTo("{}");
        assertThat(adapter.toJson(Map.of())).isEqualTo("{}");
    }

    @Test
    void ordinaryPayloadIsSerializedForTheEventLog() {
        var adapter = new EventPayloadJsonMapper(new ObjectMapper());
        assertThat(adapter.toJson(Map.of("student", "123"))).isEqualTo("{\"student\":\"123\"}");
    }

    @Test
    void nestedPayloadRetainsItsJsonShapeWithoutAWrapper() throws Exception {
        var json = new ObjectMapper();
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("eventId", "event-123");
        payload.put("details", Map.of("active", true, "count", 3,
                "recipients", java.util.List.of("first", "second")));
        payload.put("optional", null);
        var result = json.readTree(new EventPayloadJsonMapper(json).toJson(payload));
        assertThat(result).isEqualTo(json.valueToTree(payload));
        assertThat(result.has("value")).isFalse();
        assertThat(result.get("optional").isNull()).isTrue();
    }

    @Test
    void serializationFailureDoesNotExposeTheInternalExceptionToCaller() throws Exception {
        ObjectMapper mapper = mock(ObjectMapper.class);
        when(mapper.writeValueAsString(any()))
                .thenThrow(new JsonProcessingException("internal serializer secret") {});

        assertThatThrownBy(() -> new EventPayloadJsonMapper(mapper).toJson(Map.of("student", "123")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El evento contiene datos no serializables");
    }
}
