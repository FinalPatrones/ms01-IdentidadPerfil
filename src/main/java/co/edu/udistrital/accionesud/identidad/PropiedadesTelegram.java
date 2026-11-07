package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Canal de Telegram (prefijo {@code ms01.telegram}). {@code TELEGRAM_ACTIVO} es el
 * interruptor único del canal: lo leen también ms08 y el frontend.
 */
@ConfigurationProperties("ms01.telegram")
public record PropiedadesTelegram(boolean activo, String botUsuario, Duration vigenciaEnlace) {

    /** Encendido y con un bot al que enlazar. */
    public boolean disponible() {
        return activo && botUsuario != null && !botUsuario.isBlank();
    }
}
