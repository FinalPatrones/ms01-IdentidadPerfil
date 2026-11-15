package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Avatares de perfil en db21 Azure Blob (prefijo {@code ms01.avatares}, AUD-232). La cuenta,
 * el contenedor y la SAS llegan de Infisical {@code prod /ms01}; sin SAS no se sube nada (las
 * fotos responden 503 y el SVG predeterminado queda pendiente para el reconciliador).
 *
 * @param endpoint base del servicio de blobs; vacío = {@code https://<cuenta>.blob.core.windows.net}
 * @param sas      token SAS del contenedor, sin {@code ?}
 */
@ConfigurationProperties("ms01.avatares")
public record PropiedadesAvatares(
        String cuenta, String contenedor, String sas, String endpoint, Duration timeout,
        int subidasPorHora, int lote, String ms12Url, Duration ms12Timeout, Duration ms12Cache) {

    public boolean configurado() {
        return cuenta != null && !cuenta.isBlank() && contenedor != null && !contenedor.isBlank()
            && sas != null && !sas.isBlank();
    }

    /** URL del contenedor, sin barra final. */
    public String urlContenedor() {
        String base = endpoint == null || endpoint.isBlank()
            ? "https://" + cuenta + ".blob.core.windows.net" : endpoint;
        int fin = base.length();
        while (fin > 0 && base.charAt(fin - 1) == '/') {
            fin--;
        }
        return base.substring(0, fin) + "/" + contenedor;
    }

    /** SAS sin el {@code ?} inicial. */
    public String sasLimpia() {
        if (sas == null) {
            return "";
        }
        return sas.startsWith("?") ? sas.substring(1) : sas;
    }
}
