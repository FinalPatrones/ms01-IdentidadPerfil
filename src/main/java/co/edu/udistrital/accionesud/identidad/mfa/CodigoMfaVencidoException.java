package co.edu.udistrital.accionesud.identidad.mfa;

/** No hay código MFA vigente para el usuario: venció, ya se usó o nunca se pidió (401). */
public class CodigoMfaVencidoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CodigoMfaVencidoException() {
        super("El código venció o no existe; inicie sesión de nuevo");
    }

    public CodigoMfaVencidoException(String mensaje) {
        super(mensaje);
    }
}
