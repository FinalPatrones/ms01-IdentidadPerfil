package co.edu.udistrital.accionesud.identidad.eventos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.eventos.ProcesadorEventos.Resultado;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

/** ConsumidorEventos, el sobre de EventoRecibido y la regla de reintentos de RabbitConfig. */
class ConsumidorEventosTest {

    private ProcesadorEventos procesador;
    private ConsumidorEventos consumidor;

    @BeforeEach
    void preparar() {
        procesador = mock(ProcesadorEventos.class);
        consumidor = new ConsumidorEventos(procesador, JsonMapper.builder().build());
    }

    private static Message mensaje(String cuerpo) {
        return new Message(cuerpo.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void leeElSobreYDelegaEnElProcesador() {
        UUID id = UUID.randomUUID();
        when(procesador.procesar(any())).thenReturn(Resultado.APLICADO);

        consumidor.recibir(mensaje("{\"eventId\":\"" + id + "\",\"tipo\":\"CuentaBrokerCreada\","
            + "\"ocurridoEn\":\"2026-11-02T10:00:00Z\",\"usuarioId\":\"" + id + "\"}"));

        ArgumentCaptor<EventoRecibido> evento = ArgumentCaptor.forClass(EventoRecibido.class);
        verify(procesador).procesar(evento.capture());
        assertThat(evento.getValue().eventId()).isEqualTo(id);
        assertThat(evento.getValue().tipo()).isEqualTo("CuentaBrokerCreada");
        assertThat(evento.getValue().ocurridoEn()).isEqualTo(Instant.parse("2026-11-02T10:00:00Z"));
        assertThat(evento.getValue().textoOpcional("motivo")).isNull();
        assertThat(evento.getValue().uuid("usuarioId")).isEqualTo(id);
    }

    @Test
    void unMensajeQueNoCumpleElSobreVaALaDlqSinProcesarse() {
        for (String malo : new String[] {"no es json", "[1,2]", "{\"tipo\":\"X\"}",
            "{\"eventId\":\"no-uuid\",\"tipo\":\"X\",\"ocurridoEn\":\"2026-11-02T10:00:00Z\"}",
            "{\"eventId\":\"" + UUID.randomUUID() + "\",\"tipo\":\"X\",\"ocurridoEn\":\"ayer\"}"}) {
            assertThatThrownBy(() -> consumidor.recibir(mensaje(malo)))
                .as(malo).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        }
        verify(procesador, never()).procesar(any());
    }

    @Test
    void unEventoQueElProcesadorRechazaVaALaDlq() {
        when(procesador.procesar(any())).thenThrow(new EventoInvalidoException("falta el campo motivo"));

        assertThatThrownBy(() -> consumidor.recibir(mensaje("{\"eventId\":\"" + UUID.randomUUID()
            + "\",\"tipo\":\"UsuarioRestringido\",\"ocurridoEn\":\"2026-11-02T10:00:00Z\"}")))
            .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void soloSeReintentanLosErroresDeInfraestructura() {
        assertThat(RabbitConfig.reintentable(new IllegalStateException("db01 caída"))).isTrue();
        assertThat(RabbitConfig.reintentable(new IllegalStateException("envuelta",
            new AmqpRejectAndDontRequeueException("inválido")))).isFalse();
    }

    @Test
    void preferenciasVanASoporte() {
        assertThat(CanalesEventos.vaASoporte("PreferenciasActualizadas")).isTrue();
        assertThat(CanalesEventos.vaASoporte("UsuarioEstadoCambiado")).isFalse();
    }
}
