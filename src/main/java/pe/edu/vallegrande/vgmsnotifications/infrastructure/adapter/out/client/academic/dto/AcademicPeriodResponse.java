package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AcademicPeriodResponse(Integer id, String name, LocalDate startDate, LocalDate endDate, Boolean active) { }
