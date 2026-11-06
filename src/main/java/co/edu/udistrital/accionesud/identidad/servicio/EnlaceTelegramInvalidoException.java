package co.edu.udistrital.accionesud.identidad.servicio;

/** El enlace de vinculación no existe, ya se usó o venció. */
public class EnlaceTelegramInvalidoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EnlaceTelegramInvalidoException() {
        super("El enlace de Telegram no es válido o venció");
    }
}
