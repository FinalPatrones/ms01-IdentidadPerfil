package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesTelegram;
import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.UsuarioTelegram;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioTelegramRepositorio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vinculación de la cuenta con Telegram (ext08). El usuario pide un enlace de un
 * solo uso; al abrirlo y pulsar "Iniciar", el bot de ms08 entrega el token y el chat.
 * En db05 solo se guarda el hash del token, con TTL.
 */
@Service
public class TelegramServicio {

    static final String PREFIJO_VINCULO = "telegram:vinculo:";
    private static final int BYTES_TOKEN = 24;

    private final PropiedadesTelegram propiedades;
    private final UsuarioTelegramRepositorio vinculos;
    private final UsuarioRepositorio usuarios;
    private final PreferenciasServicio preferencias;
    private final StringRedisTemplate redis;
    private final Clock reloj;
    private final SecureRandom aleatorio = new SecureRandom();

    public TelegramServicio(PropiedadesTelegram propiedades, UsuarioTelegramRepositorio vinculos,
            UsuarioRepositorio usuarios, PreferenciasServicio preferencias, StringRedisTemplate redis, Clock reloj) {
        this.propiedades = propiedades;
        this.vinculos = vinculos;
        this.usuarios = usuarios;
        this.preferencias = preferencias;
        this.redis = redis;
        this.reloj = reloj;
    }

    public boolean disponible() {
        return propiedades.disponible();
    }

    @Transactional(readOnly = true)
    public EstadoTelegram estado(UUID usuarioId) {
        return new EstadoTelegram(disponible(), disponible() && vinculos.existsById(usuarioId));
    }

    /** Genera el enlace que abre el bot. Los enlaces anteriores siguen válidos hasta vencer. */
    public EnlaceTelegram generarEnlace(UUID usuarioId) {
        exigirDisponible();
        byte[] bytes = new byte[BYTES_TOKEN];
        aleatorio.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(llave(token), usuarioId.toString(), propiedades.vigenciaEnlace());
        return new EnlaceTelegram(
            "https://t.me/" + propiedades.botUsuario() + "?start=" + token,
            propiedades.vigenciaEnlace().toSeconds());
    }

    /** Completa la vinculación desde el bot. El token se consume aunque el chat esté ocupado. */
    @Transactional
    public void vincular(String token, String chatId) {
        exigirDisponible();
        String guardado = redis.opsForValue().getAndDelete(llave(token));
        if (guardado == null) {
            throw new EnlaceTelegramInvalidoException();
        }
        UUID usuarioId = UUID.fromString(guardado);
        if (!usuarios.existsById(usuarioId)) {
            throw new EnlaceTelegramInvalidoException();
        }
        vinculos.findByChatId(chatId)
            .filter(existente -> !existente.getUsuarioId().equals(usuarioId))
            .ifPresent(existente -> {
                throw new ChatTelegramOcupadoException();
            });
        vinculos.save(new UsuarioTelegram(usuarioId, chatId, reloj.instant()));
    }

    /** Quita el vínculo y el canal de las preferencias; sin vínculo no hace nada. */
    @Transactional
    public void desvincular(UUID usuarioId) {
        if (vinculos.existsById(usuarioId)) {
            vinculos.deleteById(usuarioId);
            preferencias.quitarCanal(usuarioId, CanalNotificacion.TELEGRAM);
        }
    }

    /** Chat del usuario para que ms08 le escriba. */
    @Transactional(readOnly = true)
    public String chatDe(UUID usuarioId) {
        exigirDisponible();
        return vinculos.findById(usuarioId)
            .map(UsuarioTelegram::getChatId)
            .orElseThrow(UsuarioNoEncontradoException::new);
    }

    /** El canal solo se puede elegir si está encendido y la cuenta está vinculada. */
    @Transactional(readOnly = true)
    public void validarSeleccion(UUID usuarioId, Set<CanalNotificacion> elegidos) {
        if (elegidos.contains(CanalNotificacion.TELEGRAM) && !estado(usuarioId).vinculado()) {
            throw new DatosRegistroInvalidosException(
                Map.of("notificaciones", "vincule su cuenta de Telegram antes de elegir ese canal"));
        }
    }

    private void exigirDisponible() {
        if (!disponible()) {
            throw new TelegramNoDisponibleException();
        }
    }

    private static String llave(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return PREFIJO_VINCULO + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    /** Si el canal está encendido y si esta cuenta ya está vinculada. */
    public record EstadoTelegram(boolean activo, boolean vinculado) {
    }

    /** Enlace de un solo uso y sus segundos de vigencia. */
    public record EnlaceTelegram(String enlace, long expiraEnSegundos) {
    }
}
