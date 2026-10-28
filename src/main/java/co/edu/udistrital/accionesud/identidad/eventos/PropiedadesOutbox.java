package co.edu.udistrital.accionesud.identidad.eventos;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Publicador del outbox (prefijo {@code ms01.outbox}): cada {@code intervalo}
 * toma hasta {@code lote} eventos pendientes y espera la confirmación de inf02
 * hasta {@code esperaConfirmacion}.
 */
@ConfigurationProperties("ms01.outbox")
public record PropiedadesOutbox(boolean habilitado, Duration intervalo, int lote, Duration esperaConfirmacion) {
}
