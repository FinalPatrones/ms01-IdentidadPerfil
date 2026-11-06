package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;

/**
 * Registro (prefijo {@code ms01.registro}): versión vigente del acuerdo de
 * cliente del bróker que se registra como firmada, edad mínima y límite de
 * envíos del código de verificación por ventana.
 */
public record PropiedadesRegistro(
        String versionAcuerdoCliente,
        String versionHabeasDatos,
        int edadMinima,
        int enviosMaximos,
        Duration ventanaEnvios
) {
}
