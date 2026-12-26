package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.dto;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InstitutionResponse(UUID id, String code, String name, String logoUrl, String address,
        String country, String state, @JsonProperty("provincia") @com.fasterxml.jackson.annotation.JsonAlias("province") String province,
        @JsonProperty("distrito") @com.fasterxml.jackson.annotation.JsonAlias("district") String district, Boolean active) { }
