package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.dto.InstitutionResponse;

public final class InstitutionMapper {
    private InstitutionMapper() { }
    public static InstitutionProfile toDomain(InstitutionResponse value) {
        String logo = value.logoUrl();
        if (logo != null) {
            try {
                var uri = java.net.URI.create(logo);
                if (uri.getHost() == null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) logo = null;
            } catch (IllegalArgumentException ignored) { logo = null; }
        }
        return new InstitutionProfile(value.id(), value.code(), value.name(), logo, value.address(),
                value.country(), value.state(), value.province(), value.district(), Boolean.TRUE.equals(value.active()));
    }
}
