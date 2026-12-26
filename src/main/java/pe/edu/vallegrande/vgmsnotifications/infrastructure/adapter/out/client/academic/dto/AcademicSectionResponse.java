package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AcademicSectionResponse(Integer id, Integer gradeId, String name, Boolean active) { }
