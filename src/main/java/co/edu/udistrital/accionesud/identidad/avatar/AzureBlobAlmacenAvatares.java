package co.edu.udistrital.accionesud.identidad.avatar;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * API REST de Azure Blob con la SAS del contenedor (sin el SDK de Azure, igual que el rol
 * {@code respaldos} de inf05). Put Blob con {@code If-None-Match: *}: un blob nunca se pisa.
 */
@Component
public class AzureBlobAlmacenAvatares implements AlmacenAvatares {

    private static final String VERSION_API = "2023-11-03";
    private static final String CACHE = "private, max-age=31536000, immutable";

    private final PropiedadesAvatares propiedades;
    private final RestClient http;

    public AzureBlobAlmacenAvatares(RestClient.Builder constructor, PropiedadesAvatares propiedades) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(propiedades.timeout());
        fabrica.setReadTimeout(propiedades.timeout());
        this.propiedades = propiedades;
        this.http = constructor.clone().requestFactory(fabrica)
            .defaultHeader("x-ms-version", VERSION_API).build();
    }

    @Override
    public boolean disponible() {
        return propiedades.configurado();
    }

    @Override
    public void subir(String nombre, byte[] contenido, String tipoContenido) {
        int estado = enviar(() -> http.put().uri(uri(nombre))
            .header("x-ms-blob-type", "BlockBlob")
            .header("x-ms-blob-content-type", tipoContenido)
            .header("x-ms-blob-cache-control", CACHE)
            .header(HttpHeaders.IF_NONE_MATCH, "*")
            .body(contenido)
            .exchange((peticion, respuesta) -> respuesta.getStatusCode().value()));
        // 409 BlobAlreadyExists: el mismo nombre ya se subió antes (reintento); es inmutable.
        if (estado != 201 && estado != 409) {
            throw new AlmacenNoDisponibleException("db21 rechazó la subida (" + estado + ")");
        }
    }

    @Override
    public byte[] leer(String nombre) {
        Leido leido = enviar(() -> http.get().uri(uri(nombre))
            .exchange((peticion, respuesta) -> new Leido(respuesta.getStatusCode().value(),
                respuesta.getBody().readAllBytes())));
        if (leido.estado() != 200) {
            throw new AlmacenNoDisponibleException("db21 no entregó el blob (" + leido.estado() + ")");
        }
        return leido.contenido();
    }

    @Override
    public void borrar(String nombre) {
        int estado = enviar(() -> http.method(HttpMethod.DELETE).uri(uri(nombre))
            .exchange((peticion, respuesta) -> respuesta.getStatusCode().value()));
        if (estado != 202 && estado != 404) {
            throw new AlmacenNoDisponibleException("db21 no borró el blob (" + estado + ")");
        }
    }

    /** URI ya codificada: la SAS trae caracteres escapados que no deben volver a escaparse. */
    private URI uri(String nombre) {
        if (!disponible()) {
            throw new AlmacenNoDisponibleException("db21 no está configurado (AZURE_BLOB_AVATARES_SAS)");
        }
        return URI.create(propiedades.urlContenedor() + "/" + nombre + "?" + propiedades.sasLimpia());
    }

    private static <T> T enviar(java.util.function.Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (RestClientException e) {
            throw new AlmacenNoDisponibleException("db21 no responde", e);
        }
    }

    private record Leido(int estado, byte[] contenido) {
    }
}
