package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración propia de ms01 (prefijo {@code ms01}); los valores por defecto
 * y las variables de entorno están en application.properties.
 */
@ConfigurationProperties("ms01")
public record PropiedadesMs01(Jwt jwt, Mfa mfa, Ms08 ms08) {

    /** Emisión de tokens. {@code llavePrivada} es un PEM PKCS#8 o vacío. */
    public record Jwt(String emisor, Duration duracion, String llavePrivada) {
    }

    /**
     * Código MFA: vigencia, intentos por código, pimienta del HMAC y canal de
     * envío en ms08 ({@code sms}, {@code whatsapp} o {@code correo}).
     */
    public record Mfa(Duration vigencia, int intentosMaximos, String pimienta, String canal) {

        public static final Set<String> CANALES = Set.of("sms", "whatsapp", "correo");

        public Mfa {
            canal = canal == null || canal.isBlank() ? "correo" : canal.trim().toLowerCase(Locale.ROOT);
            if (!CANALES.contains(canal)) {
                throw new IllegalArgumentException("MS01_MFA_CANAL debe ser sms, whatsapp o correo, no " + canal);
            }
        }

        /** El correo va a la dirección del usuario; SMS y WhatsApp, a su teléfono. */
        public boolean porCorreo() {
            return "correo".equals(canal);
        }
    }

    /** Cliente del endpoint interno de ms08. */
    public record Ms08(String url, Duration timeout) {
    }
}
