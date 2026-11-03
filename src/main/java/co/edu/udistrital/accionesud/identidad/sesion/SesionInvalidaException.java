package co.edu.udistrital.accionesud.identidad.sesion;

/** Refresh token ausente, vencido, revocado o reutilizado (401). */
public class SesionInvalidaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SesionInvalidaException() {
        super("La sesión no es válida; inicie sesión de nuevo");
    }
}
