package co.edu.udistrital.accionesud.identidad.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Prueba el cliente contra un servidor HTTP local que hace de ms08. */
class Ms08EnvioMfaTest {

    private HttpServer servidor;
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> rutaRecibida = new AtomicReference<>();
    private int estadoRespuesta = 202;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            rutaRecibida.set(intercambio.getRequestURI().getPath());
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            intercambio.sendResponseHeaders(estadoRespuesta, -1);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private Ms08EnvioMfa cliente() {
        return cliente("sms");
    }

    private Ms08EnvioMfa cliente(String canal) {
        String url = "http://localhost:" + servidor.getAddress().getPort();
        PropiedadesMs01 base = Fixtures.propiedades("", canal);
        PropiedadesMs01 propiedades = new PropiedadesMs01(
            base.jwt(), base.mfa(), new PropiedadesMs01.Ms08(url, Duration.ofSeconds(2)));
        return new Ms08EnvioMfa(RestClient.builder(), propiedades);
    }

    @Test
    void enviaDestinoCodigoYCanalAlEndpointInterno() {
        cliente().enviarCodigo("+573001234567", "123456");

        assertThat(rutaRecibida.get()).isEqualTo("/interno/envios/mfa");
        assertThat(cuerpoRecibido.get())
            .contains("\"destino\":\"+573001234567\"")
            .contains("\"codigo\":\"123456\"")
            .contains("\"canal\":\"sms\"");
    }

    @Test
    void usaElCanalConfigurado() {
        cliente("whatsapp").enviarCodigo("+573001234567", "123456");

        assertThat(cuerpoRecibido.get()).contains("\"canal\":\"whatsapp\"");
    }

    @Test
    void unErrorDeMs08SeVuelveEnvioMfaExceptionSinElCodigo() {
        estadoRespuesta = 503;

        assertThatThrownBy(() -> cliente().enviarCodigo("+573001234567", "123456"))
            .isInstanceOf(EnvioMfaException.class)
            .hasMessageNotContaining("123456");
    }

    @Test
    void ms08CaidoTambienEsEnvioMfaException() {
        Ms08EnvioMfa cliente = cliente();
        servidor.stop(0);

        assertThatThrownBy(() -> cliente.enviarCodigo("+573001234567", "123456"))
            .isInstanceOf(EnvioMfaException.class);
    }
}
