package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.time.LocalDate;

public record AcademicPeriod(Integer id, String name, LocalDate startDate, LocalDate endDate, boolean active) { }
