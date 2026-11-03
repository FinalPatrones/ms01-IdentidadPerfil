package co.edu.udistrital.accionesud.identidad.eventos;

/** El mensaje no cumple el contrato: no se reintenta, va a la DLQ ({@code ms01.eventos.dlq}). */
public class EventoInvalidoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EventoInvalidoException(String mensaje) {
        super(mensaje);
    }

    public EventoInvalidoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
