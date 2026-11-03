package co.edu.udistrital.accionesud.identidad.servicio;

/** La cuenta fue desactivada por un administrador (403, HU-07 CA3). */
public class CuentaInactivaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CuentaInactivaException() {
        super("La cuenta está inactiva; comuníquese con un administrador");
    }
}
