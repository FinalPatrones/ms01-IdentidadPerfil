package co.edu.udistrital.accionesud.identidad.avatar;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Prueba la consulta a ms12 contra un servidor local. */
class AsociacionesMs12Test {

    private static final UUID ID_COMISIONISTA = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ID_CLIENTE = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private HttpServer servidor;
    private final AtomicInteger llamadas = new AtomicInteger();
    private final AtomicReference<String> consulta = new AtomicReference<>();
    private int estado = 200;
    private String respuesta = "{\"vigente\":true}";

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/interno/asociaciones/vigente", intercambio -> {
            llamadas.incrementAndGet();
            consulta.set(intercambio.getRequestURI().getQuery());
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private AsociacionesMs12 cliente(Clock reloj) {
        return new AsociacionesMs12(RestClient.builder(), new PropiedadesAvatares("c", "a", "s", "",
            Duration.ofSeconds(1), 10, 50, "http://localhost:" + servidor.getAddress().getPort(),
            Duration.ofSeconds(1), Duration.ofSeconds(60)), reloj);
    }

    @Test
    void preguntaPorElParYGuardaLaRespuestaUnRato() {
        AsociacionesMs12 asociaciones = cliente(Clock.systemUTC());

        assertThat(asociaciones.vigente(ID_COMISIONISTA, ID_CLIENTE)).isTrue();
        assertThat(asociaciones.vigente(ID_COMISIONISTA, ID_CLIENTE)).isTrue();

        assertThat(llamadas).hasValue(1);
        assertThat(consulta.get()).contains("comisionistaId=" + ID_COMISIONISTA).contains("clienteId=" + ID_CLIENTE);
    }

    @Test
    void alVencerLaCacheVuelveAPreguntar() {
        AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-11-14T12:00:00Z"));
        Clock reloj = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zona) {
                return this;
            }

            @Override
            public Instant instant() {
                return ahora.get();
            }
        };
        AsociacionesMs12 asociaciones = cliente(reloj);
        assertThat(asociaciones.vigente(ID_COMISIONISTA, ID_CLIENTE)).isTrue();

        respuesta = "{\"vigente\":false}";
        ahora.set(ahora.get().plusSeconds(61));
        assertThat(asociaciones.vigente(ID_COMISIONISTA, ID_CLIENTE)).isFalse();
        assertThat(llamadas).hasValue(2);
    }

    @Test
    void fallaCerradoSiMs12RespondeMalONoExiste() {
        estado = 500;
        assertThat(cliente(Clock.systemUTC()).vigente(ID_COMISIONISTA, ID_CLIENTE)).isFalse();

        servidor.stop(0);
        assertThat(cliente(Clock.systemUTC()).vigente(ID_CLIENTE, ID_COMISIONISTA)).isFalse();
    }
}
