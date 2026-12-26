package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog;
import reactor.core.publisher.Mono;

public interface AcademicClientPort {
    Mono<AcademicCatalog> getCatalog(UUID tenantId);
}
