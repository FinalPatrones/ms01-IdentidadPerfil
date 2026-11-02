package co.edu.udistrital.accionesud.identidad.eventos;

import co.edu.udistrital.accionesud.identidad.eventos.ProcesadorEventos.Resultado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumidor de la cola {@code ms01.eventos} de {@code /critico} (la declara inf05 con
 * sus bindings y su DLQ). Un mensaje que no cumple el contrato va directo a la DLQ;
 * un error de infraestructura (db01 caída) se reintenta según
 * {@code spring.rabbitmq.listener.simple.retry.*} y después también va a la DLQ.
 * {@code MS01_EVENTOS_CONSUMIR=false} apaga el consumo (pruebas locales sin inf02).
 */
@Component
public class ConsumidorEventos {

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorEventos.class);

    private final ProcesadorEventos procesador;
    private final JsonMapper json;

    public ConsumidorEventos(ProcesadorEventos procesador, JsonMapper json) {
        this.procesador = procesador;
        this.json = json;
    }

    @RabbitListener(queues = "${ms01.eventos.cola:ms01.eventos}", autoStartup = "${ms01.eventos.consumir:true}")
    public void recibir(Message mensaje) {
        EventoRecibido evento;
        try {
            evento = EventoRecibido.de(json.readTree(mensaje.getBody()));
        } catch (JacksonException | EventoInvalidoException e) {
            LOG.warn("Evento descartado a la DLQ (message_id={}): {}",
                mensaje.getMessageProperties().getMessageId(), e.getMessage());
            throw new AmqpRejectAndDontRequeueException("Evento inválido", e);
        }
        try {
            Resultado resultado = procesador.procesar(evento);
            LOG.info("Evento {} {}: {}", evento.tipo(), evento.eventId(), resultado);
        } catch (EventoInvalidoException e) {
            LOG.warn("Evento {} {} descartado a la DLQ: {}", evento.tipo(), evento.eventId(), e.getMessage());
            throw new AmqpRejectAndDontRequeueException("Evento inválido", e);
        }
    }
}
