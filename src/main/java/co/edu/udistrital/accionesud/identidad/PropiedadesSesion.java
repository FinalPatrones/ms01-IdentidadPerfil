package co.edu.udistrital.accionesud.identidad;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Sesión y límites de intentos (prefijo {@code ms01.sesion}).
 *
 * @param refreshDuracion vigencia del refresh token (cookie HttpOnly)
 * @param cookieNombre nombre de la cookie del refresh token
 * @param cookieRuta ruta de la cookie; detrás de inf01 es {@code /api/auth}
 * @param cookieSegura {@code Secure}: solo por HTTPS (falso únicamente en local)
 * @param loginIntentosMaximos contraseñas fallidas por correo en la ventana antes de bloquear
 * @param loginIntentosIp contraseñas fallidas por IP en la ventana antes de bloquear
 * @param loginVentana ventana de los contadores de fallos
 * @param bloqueo duración del bloqueo temporal (fallos de contraseña o del código MFA)
 * @param reenvioEspera espera mínima entre dos envíos de código (HU-10 CA3)
 */
@ConfigurationProperties("ms01.sesion")
public record PropiedadesSesion(
        Duration refreshDuracion, String cookieNombre, String cookieRuta, boolean cookieSegura,
        int loginIntentosMaximos, int loginIntentosIp, Duration loginVentana, Duration bloqueo,
        Duration reenvioEspera) {
}
