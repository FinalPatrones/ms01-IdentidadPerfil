package co.edu.udistrital.accionesud.identidad.servicio;

/** La cuenta no está ACTIVO (restringida, inactiva o sin verificar): no puede mover dinero (403). */
public class CuentaNoOperaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CuentaNoOperaException() {
        super("La cuenta no puede realizar operaciones en este momento");
    }
}
