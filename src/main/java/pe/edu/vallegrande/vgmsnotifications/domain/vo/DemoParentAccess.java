package pe.edu.vallegrande.vgmsnotifications.domain.vo;

/**
 * Apoderado registrado al que se asignan las solicitudes de un dispositivo de demostración
 * cuando el DNI y el celular ingresados no pertenecen a un apoderado. Solo existe si la
 * configuración lo activa; la aprobación del colegio sigue siendo obligatoria.
 */
public record DemoParentAccess(String nationalId, String phone) {
    public static boolean isValid(String nationalId, String phone) {
        return nationalId != null && nationalId.matches("\\d{8}") && phone != null && phone.matches("\\d{9}");
    }
}
