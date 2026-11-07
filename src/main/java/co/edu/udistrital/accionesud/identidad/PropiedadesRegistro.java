package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Registro (prefijo {@code ms01.registro}): versión vigente del acuerdo de
 * cliente del bróker que se registra como firmada, edad mínima y límite de
 * envíos del código de verificación por ventana. Sin {@code @ConfigurationProperties}
 * Spring no crea el bean y ms01 no arranca (pasó en el PR de Habeas Data).
 */
@ConfigurationProperties("ms01.registro")
public record PropiedadesRegistro(
        String versionAcuerdoCliente,
        String versionHabeasDatos,
        int edadMinima,
        int enviosMaximos,
        Duration ventanaEnvios
) {
}
