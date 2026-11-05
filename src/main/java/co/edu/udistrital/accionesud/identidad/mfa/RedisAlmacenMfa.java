package co.edu.udistrital.accionesud.identidad.mfa;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * {@link AlmacenMfa} sobre db05: {@code mfa:{userId}}, {@code mfa:intentos:{userId}}
 * y {@code mfa:envios:{userId}}, todos con TTL. Con otro prefijo guarda los códigos
 * de otro propósito (la recuperación de contraseña usa {@code recuperacion:} y los
 * códigos de operación {@code otp:deposito:} y {@code otp:retiro:}).
 */
@Primary
@Component
public class RedisAlmacenMfa implements AlmacenMfa {

    public static final String PREFIJO_MFA = "mfa";

    private final StringRedisTemplate redis;
    private final String prefijo;

    @Autowired
    public RedisAlmacenMfa(StringRedisTemplate redis) {
        this(redis, PREFIJO_MFA);
    }

    public RedisAlmacenMfa(StringRedisTemplate redis, String prefijo) {
        this.redis = redis;
        this.prefijo = prefijo;
    }

    static String llaveCodigo(UUID usuarioId) {
        return PREFIJO_MFA + ":" + usuarioId;
    }

    static String llaveIntentos(UUID usuarioId) {
        return PREFIJO_MFA + ":intentos:" + usuarioId;
    }

    private String codigo(UUID usuarioId) {
        return prefijo + ":" + usuarioId;
    }

    private String intentos(UUID usuarioId) {
        return prefijo + ":intentos:" + usuarioId;
    }

    private String envios(UUID usuarioId) {
        return prefijo + ":envios:" + usuarioId;
    }

    @Override
    public void guardar(UUID usuarioId, String hashCodigo, Duration vigencia) {
        redis.delete(intentos(usuarioId));
        redis.opsForValue().set(codigo(usuarioId), hashCodigo, vigencia);
    }

    @Override
    public Optional<String> obtener(UUID usuarioId) {
        return Optional.ofNullable(redis.opsForValue().get(codigo(usuarioId)));
    }

    @Override
    public long registrarIntentoFallido(UUID usuarioId) {
        String llave = intentos(usuarioId);
        Long intentos = redis.opsForValue().increment(llave);
        // Los intentos vencen junto con el código.
        Long ttl = redis.getExpire(codigo(usuarioId));
        if (ttl != null && ttl > 0) {
            redis.expire(llave, Duration.ofSeconds(ttl));
        }
        return intentos == null ? 0 : intentos;
    }

    @Override
    public void eliminar(UUID usuarioId) {
        redis.delete(List.of(codigo(usuarioId), intentos(usuarioId)));
    }

    @Override
    public boolean consumir(UUID usuarioId) {
        boolean borrado = Boolean.TRUE.equals(redis.delete(codigo(usuarioId)));
        redis.delete(intentos(usuarioId));
        return borrado;
    }

    @Override
    public long registrarEnvio(UUID usuarioId, Duration ventana) {
        String llave = envios(usuarioId);
        Long envios = redis.opsForValue().increment(llave);
        if (envios != null && envios == 1) {
            redis.expire(llave, ventana);
        }
        return envios == null ? 0 : envios;
    }
}
