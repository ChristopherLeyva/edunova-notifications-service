package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

/** Datos de matrícula disponibles para el núcleo, independientes del contrato HTTP. */
public record StudentEnrollment(UUID studentId, Integer gradeId, Integer sectionId, Integer yearId) {
}
