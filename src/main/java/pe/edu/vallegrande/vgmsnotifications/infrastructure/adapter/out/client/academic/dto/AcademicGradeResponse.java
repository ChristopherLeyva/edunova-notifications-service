package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AcademicGradeResponse(Integer id, Integer academicYearId, String name, Boolean active) { }
