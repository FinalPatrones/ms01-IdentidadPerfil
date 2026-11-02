package co.edu.udistrital.accionesud.identidad.sesion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** RedisListaRevocacion y ContadoresRedis con Redis simulado. */
class RedisSesionTest {

    private final UUID usuario = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private StringRedisTemplate redis;
    private ValueOperations<String, String> valores;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        redis = mock(StringRedisTemplate.class);
        valores = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valores);
    }

    @Test
    void revocaUnTokenConSuVidaRestante() {
        RedisListaRevocacion lista = new RedisListaRevocacion(redis);

        lista.revocarToken("jti", Duration.ofMinutes(4));
        lista.revocarToken("vencido", Duration.ZERO);

        verify(valores).set("jwt:deny:jti", "1", Duration.ofMinutes(4));
        verify(valores, never()).set("jwt:deny:vencido", "1", Duration.ZERO);
        when(redis.hasKey("jwt:deny:jti")).thenReturn(true);
        assertThat(lista.tokenRevocado("jti")).isTrue();
        assertThat(lista.tokenRevocado("otro")).isFalse();
    }

    @Test
    void guardaYLeeLaVersionMinima() {
        RedisListaRevocacion lista = new RedisListaRevocacion(redis);

        lista.fijarVersionMinima(usuario, 3, Duration.ofMinutes(15));

        verify(valores).set("jwt:deny:usuario:" + usuario, "3", Duration.ofMinutes(15));
        assertThat(lista.versionMinima(usuario)).isEmpty();
        when(valores.get("jwt:deny:usuario:" + usuario)).thenReturn("3");
        assertThat(lista.versionMinima(usuario)).hasValue(3);
    }

    @Test
    void contadoresConVentanaYMarcas() {
        ContadoresRedis contadores = new ContadoresRedis(redis);
        when(valores.increment("c")).thenReturn(1L, 2L);

        assertThat(contadores.incrementar("c", Duration.ofMinutes(15))).isEqualTo(1);
        assertThat(contadores.incrementar("c", Duration.ofMinutes(15))).isEqualTo(2);
        verify(redis).expire("c", Duration.ofMinutes(15));

        assertThat(contadores.valor("c")).isZero();
        when(valores.get("c")).thenReturn("7");
        assertThat(contadores.valor("c")).isEqualTo(7);

        assertThat(contadores.restante("m")).isEqualTo(Duration.ZERO);
        when(redis.getExpire("m")).thenReturn(30L);
        assertThat(contadores.restante("m")).isEqualTo(Duration.ofSeconds(30));

        contadores.marcar("m", Duration.ofSeconds(60));
        verify(valores).set("m", "1", Duration.ofSeconds(60));
        when(valores.setIfAbsent("r", "1", Duration.ofSeconds(60))).thenReturn(true);
        assertThat(contadores.reservar("r", Duration.ofSeconds(60))).isTrue();
        assertThat(contadores.reservar("otra", Duration.ofSeconds(60))).isFalse();

        contadores.borrar("a", "b");
        verify(redis).delete(List.of("a", "b"));
    }
}
