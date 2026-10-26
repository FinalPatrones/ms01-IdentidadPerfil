package co.edu.udistrital.accionesud.identidad.servicio;

/** Correo o contraseña incorrectos; no se dice cuál de los dos (401). */
public class CredencialesInvalidasException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CredencialesInvalidasException() {
        super("Correo o contraseña incorrectos");
    }
}
