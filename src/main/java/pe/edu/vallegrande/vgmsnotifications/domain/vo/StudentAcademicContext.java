package pe.edu.vallegrande.vgmsnotifications.domain.vo;

public record StudentAcademicContext(String status, Integer academicYearId, String academicYearName,
        Integer gradeId, String gradeName, Integer sectionId, String sectionName) {
    public static StudentAcademicContext withoutPlacement(PlacementStatus status) {
        return new StudentAcademicContext(status.name(), null, null, null, null, null, null);
    }

    public static StudentAcademicContext placed(Integer academicYearId, String academicYearName, Integer gradeId,
            String gradeName, Integer sectionId, String sectionName) {
        return new StudentAcademicContext(PlacementStatus.AVAILABLE.name(), academicYearId, academicYearName,
                gradeId, gradeName, sectionId, sectionName);
    }
}
