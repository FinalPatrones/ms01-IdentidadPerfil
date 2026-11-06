package co.edu.udistrital.accionesud.identidad.servicio;

/** El canal está apagado ({@code TELEGRAM_ACTIVO}) o falta el usuario del bot. */
public class TelegramNoDisponibleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TelegramNoDisponibleException() {
        super("Telegram no está disponible");
    }
}
