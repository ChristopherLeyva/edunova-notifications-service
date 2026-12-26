package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InstitutionEnvelope(boolean success, InstitutionResponse data) { }
