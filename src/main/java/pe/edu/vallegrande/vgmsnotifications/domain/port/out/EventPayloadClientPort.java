package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.Map;

/** Serializa el payload de un evento entrante; la libreria concreta vive en infrastructure. */
public interface EventPayloadClientPort {

    String toJson(Map<String, Object> payload);
}
