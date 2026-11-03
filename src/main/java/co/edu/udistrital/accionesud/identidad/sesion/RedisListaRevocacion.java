package co.edu.udistrital.accionesud.identidad.sesion;

import java.time.Duration;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** {@link ListaRevocacion} sobre db05: {@code jwt:deny:{jti}} y {@code jwt:deny:usuario:{id}}, con TTL. */
@Component
public class RedisListaRevocacion implements ListaRevocacion {

    private final StringRedisTemplate redis;

    public RedisListaRevocacion(StringRedisTemplate redis) {
        this.redis = redis;
    }

    static String llaveToken(String jti) {
        return "jwt:deny:" + jti;
    }

    static String llaveUsuario(UUID usuarioId) {
        return "jwt:deny:usuario:" + usuarioId;
    }

    @Override
    public void revocarToken(String jti, Duration restante) {
        if (!restante.isNegative() && !restante.isZero()) {
            redis.opsForValue().set(llaveToken(jti), "1", restante);
        }
    }

    @Override
    public boolean tokenRevocado(String jti) {
        return Boolean.TRUE.equals(redis.hasKey(llaveToken(jti)));
    }

    @Override
    public void fijarVersionMinima(UUID usuarioId, int version, Duration vigencia) {
        redis.opsForValue().set(llaveUsuario(usuarioId), Integer.toString(version), vigencia);
    }

    @Override
    public OptionalLong versionMinima(UUID usuarioId) {
        String valor = redis.opsForValue().get(llaveUsuario(usuarioId));
        return valor == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(valor));
    }
}
