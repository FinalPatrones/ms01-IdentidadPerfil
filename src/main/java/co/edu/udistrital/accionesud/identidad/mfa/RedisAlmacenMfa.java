package co.edu.udistrital.accionesud.identidad.mfa;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** {@link AlmacenMfa} sobre db05: {@code mfa:{userId}} y {@code mfa:intentos:{userId}}, ambos con TTL. */
@Component
public class RedisAlmacenMfa implements AlmacenMfa {

    private final StringRedisTemplate redis;

    public RedisAlmacenMfa(StringRedisTemplate redis) {
        this.redis = redis;
    }

    static String llaveCodigo(UUID usuarioId) {
        return "mfa:" + usuarioId;
    }

    static String llaveIntentos(UUID usuarioId) {
        return "mfa:intentos:" + usuarioId;
    }

    @Override
    public void guardar(UUID usuarioId, String hashCodigo, Duration vigencia) {
        redis.delete(llaveIntentos(usuarioId));
        redis.opsForValue().set(llaveCodigo(usuarioId), hashCodigo, vigencia);
    }

    @Override
    public Optional<String> obtener(UUID usuarioId) {
        return Optional.ofNullable(redis.opsForValue().get(llaveCodigo(usuarioId)));
    }

    @Override
    public long registrarIntentoFallido(UUID usuarioId) {
        String llave = llaveIntentos(usuarioId);
        Long intentos = redis.opsForValue().increment(llave);
        // Los intentos vencen junto con el código.
        Long ttl = redis.getExpire(llaveCodigo(usuarioId));
        if (ttl != null && ttl > 0) {
            redis.expire(llave, Duration.ofSeconds(ttl));
        }
        return intentos == null ? 0 : intentos;
    }

    @Override
    public void eliminar(UUID usuarioId) {
        redis.delete(List.of(llaveCodigo(usuarioId), llaveIntentos(usuarioId)));
    }
}
