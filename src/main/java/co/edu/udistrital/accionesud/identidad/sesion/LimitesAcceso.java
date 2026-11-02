package co.edu.udistrital.accionesud.identidad.sesion;

import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Límites de intentos en db05 (HU-07 CA2, HU-10 CA2 y CA3), además del rate limit
 * por IP de inf01:
 * <ul>
 *   <li>{@code login:fallos:{correo}} y {@code login:fallos:ip:{ip}}: contraseñas
 *       fallidas en la ventana; al llegar al máximo por correo se bloquea.</li>
 *   <li>{@code login:bloqueo:{correo}}: bloqueo temporal del login (también al agotar
 *       los intentos del código MFA).</li>
 *   <li>{@code {proposito}:espera:{clave}}: espera mínima entre dos envíos de código.</li>
 * </ul>
 * El correo va como huella SHA-256 (sin datos personales en las llaves) y se cuenta
 * exista o no, para no revelar cuáles están registrados.
 */
@Component
public class LimitesAcceso {

    private static final String MENSAJE_BLOQUEO =
        "Demasiados intentos fallidos; espere unos minutos e intente de nuevo";
    private static final int LARGO_HUELLA = 32;

    private final ContadoresRedis contadores;
    private final PropiedadesSesion propiedades;

    public LimitesAcceso(ContadoresRedis contadores, PropiedadesSesion propiedades) {
        this.contadores = contadores;
        this.propiedades = propiedades;
    }

    /** Antes de mirar la contraseña: 429 si el correo está bloqueado o la IP superó su límite. */
    public void comprobarLogin(String correo, String ip) {
        Duration bloqueo = contadores.restante(llaveBloqueo(correo));
        if (!bloqueo.isZero()) {
            throw new DemasiadosIntentosException(MENSAJE_BLOQUEO, bloqueo);
        }
        if (ip != null && contadores.valor(llaveFallosIp(ip)) >= propiedades.loginIntentosIp()) {
            throw new DemasiadosIntentosException(MENSAJE_BLOQUEO, contadores.restante(llaveFallosIp(ip)));
        }
    }

    /** Suma un fallo de contraseña; al llegar al máximo por correo, bloquea el login. */
    public void registrarFalloLogin(String correo, String ip) {
        long fallos = contadores.incrementar(llaveFallos(correo), propiedades.loginVentana());
        if (ip != null) {
            contadores.incrementar(llaveFallosIp(ip), propiedades.loginVentana());
        }
        if (fallos >= propiedades.loginIntentosMaximos()) {
            bloquear(correo);
        }
    }

    public void loginCorrecto(String correo) {
        contadores.borrar(llaveFallos(correo));
    }

    /** Bloqueo temporal del login (HU-10 CA2: códigos MFA agotados). */
    public void bloquear(String correo) {
        contadores.marcar(llaveBloqueo(correo), propiedades.bloqueo());
        contadores.borrar(llaveFallos(correo));
    }

    /** Tras restablecer la contraseña el usuario puede volver a entrar. */
    public void desbloquear(String correo) {
        contadores.borrar(llaveFallos(correo), llaveBloqueo(correo));
    }

    /** HU-10 CA3: otro código solo tras {@code reenvioEspera}; si no, 429 con lo que falta. */
    public void esperarEntreEnvios(String proposito, String clave) {
        String llave = proposito + ":espera:" + clave;
        if (!contadores.reservar(llave, propiedades.reenvioEspera())) {
            throw new DemasiadosIntentosException(
                "Espere antes de pedir otro código", contadores.restante(llave));
        }
    }

    /** Marca un envío que no pasó por {@link #esperarEntreEnvios} (el del login): el reenvío espera desde aquí. */
    public void marcarEnvio(String proposito, String clave) {
        contadores.marcar(proposito + ":espera:" + clave, propiedades.reenvioEspera());
    }

    static String llaveFallos(String correo) {
        return "login:fallos:" + huellaCorreo(correo);
    }

    static String llaveFallosIp(String ip) {
        return "login:fallos:ip:" + ip;
    }

    static String llaveBloqueo(String correo) {
        return "login:bloqueo:" + huellaCorreo(correo);
    }

    /** SHA-256 del correo normalizado, recortado: identifica sin exponer el correo. */
    public static String huellaCorreo(String correo) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(Usuario.normalizarCorreo(correo).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, LARGO_HUELLA);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
