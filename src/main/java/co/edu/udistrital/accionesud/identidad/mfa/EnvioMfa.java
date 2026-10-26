package co.edu.udistrital.accionesud.identidad.mfa;

/** Entrega del código al usuario. El código nunca pasa por RabbitMQ. */
@FunctionalInterface
public interface EnvioMfa {

    /**
     * Envía el código al teléfono.
     *
     * @throws EnvioMfaException si el envío no fue aceptado
     */
    void enviarCodigo(String telefono, String codigo);
}
