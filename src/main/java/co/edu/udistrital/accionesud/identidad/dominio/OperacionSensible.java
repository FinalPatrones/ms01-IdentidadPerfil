package co.edu.udistrital.accionesud.identidad.dominio;

import java.util.Locale;

/**
 * Operaciones que exigen un código de un solo uso además del JWT (HU-10 CA4, HU-33).
 * Cada una guarda sus códigos aparte en db05 ({@code otp:deposito:{userId}},
 * {@code otp:retiro:{userId}}): un código pedido para un depósito nunca sirve para un
 * retiro, ni para el login.
 */
public enum OperacionSensible {
    DEPOSITO,
    RETIRO;

    /** Prefijo de las llaves en db05: {@code otp:deposito}, {@code otp:retiro}. */
    public String prefijo() {
        return "otp:" + name().toLowerCase(Locale.ROOT);
    }
}
