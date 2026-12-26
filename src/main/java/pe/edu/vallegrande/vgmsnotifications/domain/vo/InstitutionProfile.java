package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

public record InstitutionProfile(UUID id, String code, String name, String logoUrl,
        String address, String country, String state, String province, String district, boolean active) { }
