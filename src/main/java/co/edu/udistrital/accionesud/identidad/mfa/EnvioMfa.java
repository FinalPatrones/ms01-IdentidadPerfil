package co.edu.udistrital.accionesud.identidad.mfa;

/** Entrega del código al usuario. El código nunca pasa por RabbitMQ. */
@FunctionalInterface
public interface EnvioMfa {

    /**
     * Envía el código al destino: teléfono E.164 en SMS y WhatsApp, correo en {@code correo}.
     *
     * @throws EnvioMfaException si el envío no fue aceptado
     */
    void enviarCodigo(String destino, String codigo);
}
