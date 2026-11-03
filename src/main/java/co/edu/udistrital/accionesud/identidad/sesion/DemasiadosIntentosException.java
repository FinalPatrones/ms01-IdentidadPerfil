package co.edu.udistrital.accionesud.identidad.sesion;

import java.time.Duration;

/** Límite de intentos o de envíos alcanzado: 429 con {@code Retry-After}. */
public class DemasiadosIntentosException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Duration espera;

    public DemasiadosIntentosException(String mensaje, Duration espera) {
        super(mensaje);
        this.espera = espera;
    }

    public Duration getEspera() {
        return espera;
    }
}
