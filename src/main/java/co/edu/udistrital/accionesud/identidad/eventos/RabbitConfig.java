package co.edu.udistrital.accionesud.identidad.eventos;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.boot.amqp.autoconfigure.RabbitProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Conexiones a inf02. Los vhosts están aislados, así que ms01 abre una conexión a
 * cada uno: {@code /critico} (la principal: publica E01 y E03 y consume la cola
 * {@code ms01.eventos}) y {@code /soporte} (publica E02). Mismo usuario y clave
 * ({@code RABBITMQ_USER}/{@code RABBITMQ_PASSWORD} de {@code ms01.datos.env}).
 * La topología (exchange, colas, DLQ, bindings) la crea inf05, no el servicio.
 */
@Configuration
public class RabbitConfig {

    public static final String SOPORTE = "rabbitSoporte";
    private static final String CONEXION_SOPORTE = "conexionSoporte";

    @Bean
    @Primary
    CachingConnectionFactory rabbitConnectionFactory(RabbitProperties propiedades) {
        return conexion(propiedades, propiedades.getVirtualHost());
    }

    @Bean(CONEXION_SOPORTE)
    CachingConnectionFactory conexionSoporte(
            RabbitProperties propiedades, @Value("${ms01.eventos.vhost-soporte:/soporte}") String vhost) {
        return conexion(propiedades, vhost);
    }

    @Bean
    @Primary
    RabbitTemplate rabbitTemplate(ConnectionFactory rabbitConnectionFactory) {
        return new RabbitTemplate(rabbitConnectionFactory);
    }

    @Bean(SOPORTE)
    RabbitTemplate rabbitSoporte(@Qualifier(CONEXION_SOPORTE) ConnectionFactory conexion) {
        return new RabbitTemplate(conexion);
    }

    /**
     * Un mensaje que no cumple el contrato ({@link AmqpRejectAndDontRequeueException})
     * va directo a la DLQ: reintentarlo no lo arregla.
     */
    @Bean
    RabbitListenerRetrySettingsCustomizer sinReintentarRechazos() {
        return ajustes -> ajustes.setExceptionPredicate(RabbitConfig::reintentable);
    }

    static boolean reintentable(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof AmqpRejectAndDontRequeueException) {
                return false;
            }
        }
        return true;
    }

    /** Publisher confirms simples: el publicador espera el ack del lote completo. */
    static CachingConnectionFactory conexion(RabbitProperties propiedades, String vhost) {
        CachingConnectionFactory conexion = new CachingConnectionFactory(
            propiedades.getHost(), propiedades.getPort() == null ? 5672 : propiedades.getPort());
        conexion.setUsername(propiedades.getUsername());
        conexion.setPassword(propiedades.getPassword());
        conexion.setVirtualHost(vhost);
        conexion.setPublisherConfirmType(ConfirmType.SIMPLE);
        return conexion;
    }
}
