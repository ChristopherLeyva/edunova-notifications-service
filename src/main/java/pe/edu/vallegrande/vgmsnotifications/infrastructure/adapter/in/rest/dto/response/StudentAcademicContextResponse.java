package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

public record StudentAcademicContextResponse(String status, Integer academicYearId, String academicYearName,
        Integer gradeId, String gradeName, Integer sectionId, String sectionName) { }
