package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.UUID;

public record InstitutionContextResponse(UUID id, String code, String name, String logoUrl, String address,
        String country, String state, String province, String district, boolean active) { }
