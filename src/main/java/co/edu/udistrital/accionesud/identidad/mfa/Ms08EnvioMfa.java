package co.edu.udistrital.accionesud.identidad.mfa;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link EnvioMfa} por el endpoint síncrono {@code POST /interno/envios/mfa} de ms08,
 * por el canal de {@code MS01_MFA_CANAL} (WhatsApp mientras Twilio esté en sandbox).
 */
@Component
public class Ms08EnvioMfa implements EnvioMfa {

    private final RestClient cliente;
    private final String canal;

    public Ms08EnvioMfa(RestClient.Builder constructor, PropiedadesMs01 propiedades) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(propiedades.ms08().timeout());
        fabrica.setReadTimeout(propiedades.ms08().timeout());
        this.cliente = constructor
            .baseUrl(propiedades.ms08().url())
            .requestFactory(fabrica)
            .build();
        this.canal = propiedades.mfa().canal();
    }

    @Override
    public void enviarCodigo(String telefono, String codigo) {
        try {
            cliente.post()
                .uri("/interno/envios/mfa")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SolicitudEnvioMfa(telefono, codigo, canal))
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientException e) {
            // El mensaje de la excepción no incluye el cuerpo, así que no filtra el código.
            throw new EnvioMfaException("ms08 no aceptó el envío del código MFA", e);
        }
    }

    record SolicitudEnvioMfa(String destino, String codigo, String canal) {
    }
}
