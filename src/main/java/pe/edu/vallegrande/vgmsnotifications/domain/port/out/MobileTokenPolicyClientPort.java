package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

/** Vigencia de los tokens moviles; la configuracion vive en infrastructure. */
public interface MobileTokenPolicyClientPort {

    long accessTokenExpMs();

    long refreshTokenExpHours();

    long accessExpMinutes();
}
