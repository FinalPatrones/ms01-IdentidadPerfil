package co.edu.udistrital.accionesud.identidad.servicio;

/** La cuenta en el bróker ya existe: los datos no se corrigen desde la app (409). */
public class CorreccionNoPermitidaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CorreccionNoPermitidaException() {
        super("Tu cuenta en el bróker ya está abierta; para cambiar estos datos contacta a soporte");
    }
}
