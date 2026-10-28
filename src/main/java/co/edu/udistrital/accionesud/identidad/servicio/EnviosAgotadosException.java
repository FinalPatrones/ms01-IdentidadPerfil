package co.edu.udistrital.accionesud.identidad.servicio;

/** Se superó el límite de envíos del código en la ventana (429). */
public class EnviosAgotadosException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EnviosAgotadosException() {
        super("Ya se enviaron demasiados códigos; espere unos minutos e intente de nuevo");
    }
}
