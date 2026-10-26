package co.edu.udistrital.accionesud.identidad.servicio;

/** Ya existe un usuario con ese correo (409). */
public class CorreoYaRegistradoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CorreoYaRegistradoException() {
        super("Ya existe un usuario con ese correo");
    }

    public CorreoYaRegistradoException(Throwable causa) {
        super("Ya existe un usuario con ese correo", causa);
    }
}
