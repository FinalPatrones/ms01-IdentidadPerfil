package co.edu.udistrital.accionesud.identidad.eventos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas (el publicador del outbox) salvo que se apague. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "ms01.outbox.habilitado", havingValue = "true", matchIfMissing = true)
public class ProgramacionConfig {
}
