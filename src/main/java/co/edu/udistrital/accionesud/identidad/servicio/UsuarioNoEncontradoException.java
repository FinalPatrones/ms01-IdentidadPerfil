package co.edu.udistrital.accionesud.identidad.servicio;

/** No existe el usuario o no tiene datos para el bróker (404). */
public class UsuarioNoEncontradoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UsuarioNoEncontradoException() {
        super("Usuario no encontrado");
    }
}
