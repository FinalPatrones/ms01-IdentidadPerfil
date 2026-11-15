package co.edu.udistrital.accionesud.identidad.avatar;

import org.springframework.http.HttpStatus;

/** La foto no cumple el contrato: 413 (tamaño), 415 (no es PNG) o 422 (dimensiones o forma). */
public class FotoInvalidaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus estado;

    public FotoInvalidaException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public FotoInvalidaException(HttpStatus estado, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.estado = estado;
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
