package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;
import reactor.core.publisher.Mono;

public interface InstitutionClientPort {
    Mono<InstitutionProfile> getInstitution(UUID id);
}
