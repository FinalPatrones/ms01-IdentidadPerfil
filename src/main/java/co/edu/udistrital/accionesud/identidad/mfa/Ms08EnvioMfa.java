package co.edu.udistrital.accionesud.identidad.mfa;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@link EnvioMfa} por el endpoint síncrono {@code POST /interno/envios/mfa} de ms08. */
@Component
public class Ms08EnvioMfa implements EnvioMfa {

    private final RestClient cliente;

    public Ms08EnvioMfa(RestClient.Builder constructor, PropiedadesMs01 propiedades) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(propiedades.ms08().timeout());
        fabrica.setReadTimeout(propiedades.ms08().timeout());
        this.cliente = constructor
            .baseUrl(propiedades.ms08().url())
            .requestFactory(fabrica)
            .build();
    }

    @Override
    public void enviarCodigo(String telefono, String codigo) {
        try {
            cliente.post()
                .uri("/interno/envios/mfa")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SolicitudEnvioMfa(telefono, codigo, "sms"))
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
