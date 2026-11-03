package co.edu.udistrital.accionesud.identidad.eventos;

import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publicador del outbox transaccional (S3-03 · catálogo §8). Cada vuelta, en una
 * sola transacción: bloquea un lote de pendientes con {@code FOR UPDATE SKIP LOCKED},
 * lo publica en {@code acciones.eventos} del vhost de cada evento
 * ({@link CanalesEventos}: {@code /critico} o {@code /soporte}) con la clave de
 * enrutamiento igual al tipo, espera los publisher confirms y solo entonces marca
 * {@code publicado_en}. Si un vhost no confirma, sus eventos no se marcan y se
 * reintentan en la siguiente vuelta (entrega al menos una vez; los consumidores
 * deduplican por {@code eventId}); los del otro vhost sí se marcan.
 */
@Component
@ConditionalOnProperty(name = "ms01.outbox.habilitado", havingValue = "true", matchIfMissing = true)
public class PublicadorOutbox {

    public static final String EXCHANGE = "acciones.eventos";

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorOutbox.class);

    private final OutboxRepositorio outbox;
    private final RabbitTemplate critico;
    private final RabbitTemplate soporte;
    private final TransactionTemplate transaccion;
    private final PropiedadesOutbox propiedades;
    private final Clock reloj;

    public PublicadorOutbox(OutboxRepositorio outbox, RabbitTemplate critico,
            @Qualifier(RabbitConfig.SOPORTE) RabbitTemplate soporte, PlatformTransactionManager transacciones,
            PropiedadesOutbox propiedades, Clock reloj) {
        this.outbox = outbox;
        this.critico = critico;
        this.soporte = soporte;
        this.transaccion = new TransactionTemplate(transacciones);
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${ms01.outbox.intervalo:1s}")
    public void publicarPendientes() {
        try {
            Integer publicados = transaccion.execute(estado -> publicarLote());
            if (publicados != null && publicados > 0) {
                LOG.info("Outbox: {} eventos publicados en inf02", publicados);
            }
        } catch (AmqpException e) {
            // inf02 caído o sin confirmar: los eventos siguen pendientes en db01.
            LOG.warn("Outbox: inf02 no confirmó el lote; se reintenta en la siguiente vuelta: {}", e.getMessage());
        }
    }

    private int publicarLote() {
        List<EventoOutbox> pendientes = outbox.tomarPendientes(propiedades.lote());
        if (pendientes.isEmpty()) {
            return 0;
        }
        Map<Boolean, List<EventoOutbox>> porVhost = pendientes.stream()
            .collect(Collectors.partitioningBy(e -> CanalesEventos.vaASoporte(e.getTipoEvento())));
        List<UUID> publicados = new ArrayList<>();
        publicados.addAll(enviar(critico, porVhost.get(false), "/critico"));
        publicados.addAll(enviar(soporte, porVhost.get(true), "/soporte"));
        if (!publicados.isEmpty()) {
            outbox.marcarPublicados(publicados, reloj.instant());
        }
        return publicados.size();
    }

    /** Publica el grupo y espera los confirms; si el vhost falla devuelve vacío y el grupo queda pendiente. */
    private List<UUID> enviar(RabbitTemplate rabbit, List<EventoOutbox> eventos, String vhost) {
        if (eventos.isEmpty()) {
            return List.of();
        }
        try {
            rabbit.invoke(operaciones -> {
                for (EventoOutbox evento : eventos) {
                    operaciones.send(EXCHANGE, evento.getTipoEvento(), mensaje(evento));
                }
                operaciones.waitForConfirmsOrDie(propiedades.esperaConfirmacion().toMillis());
                return null;
            });
            return eventos.stream().map(EventoOutbox::getId).toList();
        } catch (AmqpException e) {
            LOG.warn("Outbox: {} no confirmó {} eventos; se reintentan en la siguiente vuelta: {}",
                vhost, eventos.size(), e.getMessage());
            return List.of();
        }
    }

    static Message mensaje(EventoOutbox evento) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setMessageId(evento.getId().toString());
        propiedades.setType(evento.getTipoEvento());
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        propiedades.setContentEncoding(StandardCharsets.UTF_8.name());
        propiedades.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        propiedades.setTimestamp(Date.from(evento.getCreadoEn()));
        propiedades.setAppId(FabricaEventos.PRODUCTOR);
        return new Message(evento.getPayload().getBytes(StandardCharsets.UTF_8), propiedades);
    }
}
