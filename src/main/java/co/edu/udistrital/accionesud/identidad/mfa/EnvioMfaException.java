package co.edu.udistrital.accionesud.identidad.mfa;

/** ms08 no pudo enviar el código MFA (503). */
public class EnvioMfaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EnvioMfaException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
