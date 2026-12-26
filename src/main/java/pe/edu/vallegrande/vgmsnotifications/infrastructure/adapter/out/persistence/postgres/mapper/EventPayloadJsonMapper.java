package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPayloadClientPort;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Converts domain event data to the JSON document stored in the event log. */
@Component
public class EventPayloadJsonMapper implements EventPayloadClientPort {

    private static final Logger log = LoggerFactory.getLogger(EventPayloadJsonMapper.class);

    private final ObjectMapper objectMapper;

    public EventPayloadJsonMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String toJson(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(objectMapper.valueToTree(payload));
        } catch (Exception e) {
            log.warn("Event payload serialization failed errorType={}", e.getClass().getSimpleName());
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                    "El evento contiene datos no serializables");
        }
    }
}
