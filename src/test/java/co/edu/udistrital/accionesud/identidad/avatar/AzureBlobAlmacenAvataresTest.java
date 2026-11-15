package co.edu.udistrital.accionesud.identidad.avatar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Prueba el cliente REST contra un servidor local que hace de Azure Blob. */
class AzureBlobAlmacenAvataresTest {

    private HttpServer servidor;
    private final List<String> peticiones = new CopyOnWriteArrayList<>();
    private final Map<String, String> cabeceras = new ConcurrentHashMap<>();
    private int estado = 201;
    private byte[] cuerpo = new byte[0];

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.add(intercambio.getRequestMethod() + " " + intercambio.getRequestURI());
            intercambio.getRequestHeaders().forEach((k, v) -> cabeceras.put(k.toLowerCase(Locale.ROOT), v.get(0)));
            intercambio.getRequestBody().readAllBytes();
            intercambio.sendResponseHeaders(estado, cuerpo.length == 0 ? -1 : cuerpo.length);
            if (cuerpo.length > 0) {
                intercambio.getResponseBody().write(cuerpo);
            }
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private AzureBlobAlmacenAvatares almacen(String sas) {
        return new AzureBlobAlmacenAvatares(RestClient.builder(), new PropiedadesAvatares("cuenta", "avatares", sas,
            "http://localhost:" + servidor.getAddress().getPort() + "/", Duration.ofSeconds(2), 10, 50,
            "http://localhost:1", Duration.ofMillis(200), Duration.ofSeconds(60)));
    }

    @Test
    void subeConSasYSinPisarBlobsExistentes() {
        almacen("?sv=2023&sig=abc").subir("usuarios/u1/foto-v1.png", new byte[] {1, 2, 3}, "image/png");

        assertThat(peticiones).containsExactly("PUT /avatares/usuarios/u1/foto-v1.png?sv=2023&sig=abc");
        assertThat(cabeceras).containsEntry("x-ms-blob-type", "BlockBlob")
            .containsEntry("x-ms-blob-content-type", "image/png")
            .containsEntry("if-none-match", "*")
            .containsEntry("x-ms-blob-cache-control", "private, max-age=31536000, immutable");
    }

    @Test
    void unBlobQueYaExisteSeDaPorSubido() {
        estado = 409;
        almacen("sig=abc").subir("usuarios/u1/predeterminado-v1.svg", new byte[] {1}, "image/svg+xml");
        assertThat(peticiones).hasSize(1);
    }

    @Test
    void unErrorDeAzureEsAlmacenNoDisponible() {
        estado = 403;
        AzureBlobAlmacenAvatares almacen = almacen("sig=abc");
        assertThatThrownBy(() -> almacen.subir("x.png", new byte[] {1}, "image/png"))
            .isInstanceOf(AlmacenNoDisponibleException.class).hasMessageContaining("403");
        assertThatThrownBy(() -> almacen.leer("x.png")).isInstanceOf(AlmacenNoDisponibleException.class);
        assertThatThrownBy(() -> almacen.borrar("x.png")).isInstanceOf(AlmacenNoDisponibleException.class);
    }

    @Test
    void leeYBorra() {
        estado = 200;
        cuerpo = new byte[] {9, 8, 7};
        assertThat(almacen("sig=abc").leer("usuarios/u1/foto-v2.png")).containsExactly(9, 8, 7);

        cuerpo = new byte[0];
        estado = 202;
        almacen("sig=abc").borrar("usuarios/u1/foto-v1.png");
        estado = 404;
        almacen("sig=abc").borrar("usuarios/u1/foto-v1.png");
        assertThat(peticiones).last().asString().startsWith("DELETE /avatares/usuarios/u1/foto-v1.png");
    }

    @Test
    void sinSasNoEstaDisponibleNiLlamaAAzure() {
        AzureBlobAlmacenAvatares almacen = almacen("");
        assertThat(almacen.disponible()).isFalse();
        assertThatThrownBy(() -> almacen.leer("x.png")).isInstanceOf(AlmacenNoDisponibleException.class);
        assertThat(peticiones).isEmpty();
    }

    @Test
    void azureCaidoEsAlmacenNoDisponible() {
        AzureBlobAlmacenAvatares almacen = almacen("sig=abc");
        servidor.stop(0);
        assertThatThrownBy(() -> almacen.leer("x.png")).isInstanceOf(AlmacenNoDisponibleException.class);
    }

    @Test
    void sinEndpointUsaElDominioDeAzure() {
        PropiedadesAvatares propiedades = new PropiedadesAvatares("accionesudpatrones", "avatares", "sig=1", "",
            Duration.ofSeconds(1), 10, 50, "", Duration.ofMillis(1), Duration.ofSeconds(1));
        assertThat(propiedades.urlContenedor())
            .isEqualTo("https://accionesudpatrones.blob.core.windows.net/avatares");
        assertThat(new PropiedadesAvatares(null, "a", "s", null, null, 0, 0, null, null, null).configurado())
            .isFalse();
        assertThat(new PropiedadesAvatares("c", "a", null, null, null, 0, 0, null, null, null).sasLimpia())
            .isEmpty();
    }
}
