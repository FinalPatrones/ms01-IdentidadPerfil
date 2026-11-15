package co.edu.udistrital.accionesud.identidad.avatar;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.stereotype.Component;

/**
 * API REST de Azure Blob con la SAS del contenedor (sin el SDK de Azure, igual que el rol
 * {@code respaldos} de inf05). Put Blob con {@code If-None-Match: *}: un blob nunca se pisa.
 */
@Component
public class AzureBlobAlmacenAvatares implements AlmacenAvatares {

    private static final String VERSION_API = "2023-11-03";
    private static final String CACHE = "private, max-age=31536000, immutable";

    private final PropiedadesAvatares propiedades;
    private final HttpClient http;

    public AzureBlobAlmacenAvatares(PropiedadesAvatares propiedades) {
        this.propiedades = propiedades;
        this.http = HttpClient.newBuilder().connectTimeout(propiedades.timeout()).build();
    }

    @Override
    public boolean disponible() {
        return propiedades.configurado();
    }

    @Override
    public void subir(String nombre, byte[] contenido, String tipoContenido) {
        HttpRequest peticion = base(nombre)
            .header("x-ms-blob-type", "BlockBlob")
            .header("x-ms-blob-content-type", tipoContenido)
            .header("x-ms-blob-cache-control", CACHE)
            .header("If-None-Match", "*")
            .PUT(HttpRequest.BodyPublishers.ofByteArray(contenido))
            .build();
        int estado = enviar(peticion, HttpResponse.BodyHandlers.discarding()).statusCode();
        // 409 BlobAlreadyExists: el mismo nombre ya se subió antes (reintento); es inmutable.
        if (estado != 201 && estado != 409) {
            throw new AlmacenNoDisponibleException("db21 rechazó la subida (" + estado + ")");
        }
    }

    @Override
    public byte[] leer(String nombre) {
        HttpResponse<byte[]> respuesta = enviar(base(nombre).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        if (respuesta.statusCode() != 200) {
            throw new AlmacenNoDisponibleException("db21 no entregó el blob (" + respuesta.statusCode() + ")");
        }
        return respuesta.body();
    }

    @Override
    public void borrar(String nombre) {
        int estado = enviar(base(nombre).DELETE().build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        if (estado != 202 && estado != 404) {
            throw new AlmacenNoDisponibleException("db21 no borró el blob (" + estado + ")");
        }
    }

    private HttpRequest.Builder base(String nombre) {
        if (!disponible()) {
            throw new AlmacenNoDisponibleException("db21 no está configurado (AZURE_BLOB_AVATARES_SAS)");
        }
        URI uri = URI.create(propiedades.urlContenedor() + "/" + nombre + "?" + propiedades.sasLimpia());
        return HttpRequest.newBuilder(uri).timeout(propiedades.timeout()).header("x-ms-version", VERSION_API);
    }

    private <T> HttpResponse<T> enviar(HttpRequest peticion, HttpResponse.BodyHandler<T> manejador) {
        try {
            return http.send(peticion, manejador);
        } catch (IOException e) {
            throw new AlmacenNoDisponibleException("db21 no responde", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AlmacenNoDisponibleException("Interrumpido hablando con db21", e);
        }
    }
}
