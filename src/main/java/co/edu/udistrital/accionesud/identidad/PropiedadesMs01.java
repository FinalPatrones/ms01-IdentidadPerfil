package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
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

    /** Código MFA: vigencia, intentos por código y pimienta del HMAC. */
    public record Mfa(Duration vigencia, int intentosMaximos, String pimienta) {
    }

    /** Cliente del endpoint interno de ms08. */
    public record Ms08(String url, Duration timeout) {
    }
}
