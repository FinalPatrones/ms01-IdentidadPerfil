package co.edu.udistrital.accionesud.identidad.avatar;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Pregunta a ms12 si un comisionista tiene asociación vigente con un cliente, para dejarle ver
 * su foto (AUD-232). Falla cerrado: si ms12 no existe, tarda o responde mal, la respuesta es no.
 * Guarda la respuesta en memoria un rato corto para no consultar en cada imagen de una cartera.
 */
@Component
public class AsociacionesMs12 {

    private static final Logger LOG = LoggerFactory.getLogger(AsociacionesMs12.class);
    private static final int MAXIMO_EN_CACHE = 10_000;

    private final RestClient http;
    private final PropiedadesAvatares propiedades;
    private final Clock reloj;
    private final Map<String, Respuesta> cache = new ConcurrentHashMap<>();

    public AsociacionesMs12(RestClient.Builder constructor, PropiedadesAvatares propiedades, Clock reloj) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(propiedades.ms12Timeout());
        fabrica.setReadTimeout(propiedades.ms12Timeout());
        this.http = constructor.clone().baseUrl(propiedades.ms12Url()).requestFactory(fabrica).build();
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    public boolean vigente(UUID comisionistaId, UUID clienteId) {
        String llave = comisionistaId + ":" + clienteId;
        Instant ahora = reloj.instant();
        Respuesta guardada = cache.get(llave);
        if (guardada != null && guardada.vence().isAfter(ahora)) {
            return guardada.vigente();
        }
        boolean vigente = consultar(comisionistaId, clienteId);
        if (cache.size() >= MAXIMO_EN_CACHE) {
            cache.clear();
        }
        cache.put(llave, new Respuesta(vigente, ahora.plus(propiedades.ms12Cache())));
        return vigente;
    }

    private boolean consultar(UUID comisionistaId, UUID clienteId) {
        try {
            Vigencia vigencia = http.get()
                .uri(u -> u.path("/interno/asociaciones/vigente")
                    .queryParam("comisionistaId", comisionistaId)
                    .queryParam("clienteId", clienteId)
                    .build())
                .retrieve()
                .body(Vigencia.class);
            return vigencia != null && vigencia.vigente();
        } catch (RestClientException e) {
            LOG.debug("ms12 no confirmó la asociación ({}); se niega la foto", e.getMessage());
            return false;
        }
    }

    record Vigencia(boolean vigente) {
    }

    private record Respuesta(boolean vigente, Instant vence) {
    }
}
