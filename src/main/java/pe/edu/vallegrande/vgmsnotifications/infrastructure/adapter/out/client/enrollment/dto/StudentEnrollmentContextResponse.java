package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StudentEnrollmentContextResponse(
        UUID studentId,
        @JsonProperty("institucionId")
        UUID institutionId,
        Integer academicYearId,
        Integer gradeId,
        Integer sectionId,
        Boolean isActive) { }
