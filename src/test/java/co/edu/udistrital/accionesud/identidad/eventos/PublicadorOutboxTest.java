package co.edu.udistrital.accionesud.identidad.eventos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpTimeoutException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

class PublicadorOutboxTest {

    private static final Instant MAS_TARDE = Fixtures.AHORA.plusSeconds(3);

    private final FabricaEventos fabrica = new FabricaEventos(JsonMapper.builder().build());
    private OutboxRepositorio outbox;
    private RabbitOperations operaciones;
    private RabbitOperations operacionesSoporte;
    private PublicadorOutbox publicador;
    private EventoOutbox evento;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        outbox = mock(OutboxRepositorio.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        operaciones = mock(RabbitOperations.class);
        doAnswer(i -> i.getArgument(0, RabbitOperations.OperationsCallback.class).doInRabbit(operaciones))
            .when(rabbit).invoke(any());
        RabbitTemplate soporte = mock(RabbitTemplate.class);
        operacionesSoporte = mock(RabbitOperations.class);
        doAnswer(i -> i.getArgument(0, RabbitOperations.OperationsCallback.class).doInRabbit(operacionesSoporte))
            .when(soporte).invoke(any());
        publicador = new PublicadorOutbox(outbox, rabbit, soporte, mock(PlatformTransactionManager.class),
            new PropiedadesOutbox(true, Duration.ofSeconds(1), 100, Duration.ofSeconds(5)),
            Clock.fixed(MAS_TARDE, ZoneOffset.UTC));
        evento = fabrica.nuevo("UsuarioRegistrado", "Usuario", UUID.randomUUID(), Map.of("correo", "a@b.co"),
            Fixtures.AHORA);
    }

    @Test
    void publicaEnElExchangeConLaClaveDelTipoYMarcaTrasLaConfirmacion() {
        when(outbox.tomarPendientes(100)).thenReturn(List.of(evento));

        publicador.publicarPendientes();

        ArgumentCaptor<Message> mensaje = ArgumentCaptor.forClass(Message.class);
        verify(operaciones).send(eq("acciones.eventos"), eq("UsuarioRegistrado"), mensaje.capture());
        verify(operaciones).waitForConfirmsOrDie(5000);
        verify(outbox).marcarPublicados(List.of(evento.getId()), MAS_TARDE);

        Message enviado = mensaje.getValue();
        assertThat(new String(enviado.getBody(), StandardCharsets.UTF_8)).isEqualTo(evento.getPayload());
        assertThat(enviado.getMessageProperties().getMessageId()).isEqualTo(evento.getId().toString());
        assertThat(enviado.getMessageProperties().getType()).isEqualTo("UsuarioRegistrado");
        assertThat(enviado.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(enviado.getMessageProperties().getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(enviado.getMessageProperties().getAppId()).isEqualTo("ms01");
        assertThat(enviado.getMessageProperties().getTimestamp().toInstant()).isEqualTo(Fixtures.AHORA);
    }

    @Test
    void sinPendientesNoTocaRabbit() {
        when(outbox.tomarPendientes(100)).thenReturn(List.of());

        publicador.publicarPendientes();

        verify(operaciones, never()).send(any(String.class), any(String.class), any(Message.class));
        verify(outbox, never()).marcarPublicados(anyCollection(), any());
    }

    @Test
    void siInf02NoConfirmaNoSeMarcaNadaYNoRevienta() {
        when(outbox.tomarPendientes(100)).thenReturn(List.of(evento));
        doThrow(new AmqpTimeoutException("sin confirmación")).when(operaciones).waitForConfirmsOrDie(anyLong());

        publicador.publicarPendientes();

        verify(outbox, never()).marcarPublicados(anyCollection(), any());
    }

    @Test
    void preferenciasActualizadasVaASoporteYElRestoACritico() {
        EventoOutbox preferencias = fabrica.nuevo("PreferenciasActualizadas", "Usuario", UUID.randomUUID(),
            Map.of("usuarioId", "x"), Fixtures.AHORA);
        when(outbox.tomarPendientes(100)).thenReturn(List.of(evento, preferencias));

        publicador.publicarPendientes();

        verify(operaciones).send(eq("acciones.eventos"), eq("UsuarioRegistrado"), any(Message.class));
        verify(operacionesSoporte).send(eq("acciones.eventos"), eq("PreferenciasActualizadas"), any(Message.class));
        verify(operaciones, never()).send(any(String.class), eq("PreferenciasActualizadas"), any(Message.class));
        verify(outbox).marcarPublicados(List.of(evento.getId(), preferencias.getId()), MAS_TARDE);
    }

    @Test
    void siSoporteNoConfirmaSoloSeMarcanLosDeCritico() {
        EventoOutbox preferencias = fabrica.nuevo("PreferenciasActualizadas", "Usuario", UUID.randomUUID(),
            Map.of("usuarioId", "x"), Fixtures.AHORA);
        when(outbox.tomarPendientes(100)).thenReturn(List.of(evento, preferencias));
        doThrow(new AmqpTimeoutException("sin confirmación")).when(operacionesSoporte).waitForConfirmsOrDie(anyLong());

        publicador.publicarPendientes();

        verify(outbox).marcarPublicados(List.of(evento.getId()), MAS_TARDE);
    }
}
