package co.edu.udistrital.accionesud.identidad.avatar;

/** db21 no respondió, rechazó la operación o no hay credenciales: 503. */
public class AlmacenNoDisponibleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AlmacenNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public AlmacenNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
