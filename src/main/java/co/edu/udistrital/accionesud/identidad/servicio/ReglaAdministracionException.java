package co.edu.udistrital.accionesud.identidad.servicio;

/** Una regla de la administración de usuarios impide el cambio (409). */
public class ReglaAdministracionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReglaAdministracionException(String mensaje) {
        super(mensaje);
    }
}
