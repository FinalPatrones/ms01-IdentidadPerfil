package co.edu.udistrital.accionesud.identidad.sesion;

import java.time.Duration;
import java.util.Arrays;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Contadores y marcas con TTL en db05 para los límites de intentos: fallos de
 * login por correo e IP, bloqueos temporales y esperas entre reenvíos.
 */
@Component
public class ContadoresRedis {

    private final StringRedisTemplate redis;

    public ContadoresRedis(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Suma uno; la primera vez fija la ventana como TTL. */
    public long incrementar(String llave, Duration ventana) {
        Long valor = redis.opsForValue().increment(llave);
        if (valor != null && valor == 1) {
            redis.expire(llave, ventana);
        }
        return valor == null ? 0 : valor;
    }

    public long valor(String llave) {
        String valor = redis.opsForValue().get(llave);
        return valor == null ? 0 : Long.parseLong(valor);
    }

    /** Tiempo que le queda a la marca, o cero si no existe. */
    public Duration restante(String llave) {
        Long segundos = redis.getExpire(llave);
        return segundos == null || segundos <= 0 ? Duration.ZERO : Duration.ofSeconds(segundos);
    }

    public void marcar(String llave, Duration duracion) {
        redis.opsForValue().set(llave, "1", duracion);
    }

    /** Pone la marca si no existía (SET NX); falso si ya estaba. */
    public boolean reservar(String llave, Duration duracion) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(llave, "1", duracion));
    }

    public void borrar(String... llaves) {
        redis.delete(Arrays.asList(llaves));
    }
}
