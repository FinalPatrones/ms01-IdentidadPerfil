package co.edu.udistrital.accionesud.identidad.servicio;

/** El usuario no tiene perfil bursátil: es un usuario interno (409). */
public class PerfilNoDisponibleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PerfilNoDisponibleException() {
        super("Solo los inversionistas tienen perfil bursátil e intereses");
    }
}
