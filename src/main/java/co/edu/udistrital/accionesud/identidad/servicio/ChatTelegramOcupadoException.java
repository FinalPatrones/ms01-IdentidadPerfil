package co.edu.udistrital.accionesud.identidad.servicio;

/** La cuenta de Telegram ya está vinculada a otro usuario. */
public class ChatTelegramOcupadoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChatTelegramOcupadoException() {
        super("La cuenta de Telegram ya está vinculada a otro usuario");
    }
}
