package co.edu.udistrital.accionesud.identidad.mfa;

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

class RedisAlmacenMfaTest {

    private final UUID usuario = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private StringRedisTemplate redis;
    private ValueOperations<String, String> valores;
    private RedisAlmacenMfa almacen;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        redis = mock(StringRedisTemplate.class);
        valores = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valores);
        almacen = new RedisAlmacenMfa(redis);
    }

    @Test
    void usaLasLlavesDelCatalogo() {
        assertThat(RedisAlmacenMfa.llaveCodigo(usuario)).isEqualTo("mfa:" + usuario);
        assertThat(RedisAlmacenMfa.llaveIntentos(usuario)).isEqualTo("mfa:intentos:" + usuario);
    }

    @Test
    void guardarReiniciaLosIntentosYPoneTtl() {
        almacen.guardar(usuario, "hash", Duration.ofMinutes(5));

        verify(redis).delete("mfa:intentos:" + usuario);
        verify(valores).set("mfa:" + usuario, "hash", Duration.ofMinutes(5));
    }

    @Test
    void obtenerDevuelveVacioSiNoHayCodigo() {
        assertThat(almacen.obtener(usuario)).isEmpty();

        when(valores.get("mfa:" + usuario)).thenReturn("hash");
        assertThat(almacen.obtener(usuario)).contains("hash");
    }

    @Test
    void elContadorDeIntentosVenceConElCodigo() {
        when(valores.increment("mfa:intentos:" + usuario)).thenReturn(2L);
        when(redis.getExpire("mfa:" + usuario)).thenReturn(120L);

        assertThat(almacen.registrarIntentoFallido(usuario)).isEqualTo(2);
        verify(redis).expire("mfa:intentos:" + usuario, Duration.ofSeconds(120));
    }

    @Test
    void sinTtlDelCodigoNoTocaLaExpiracion() {
        when(valores.increment("mfa:intentos:" + usuario)).thenReturn(null);
        when(redis.getExpire("mfa:" + usuario)).thenReturn(-2L);

        assertThat(almacen.registrarIntentoFallido(usuario)).isZero();
        verify(redis, never()).expire("mfa:intentos:" + usuario, Duration.ofSeconds(-2));
    }

    @Test
    void eliminarBorraCodigoEIntentos() {
        almacen.eliminar(usuario);

        verify(redis).delete(List.of("mfa:" + usuario, "mfa:intentos:" + usuario));
    }

    @Test
    void elContadorDeEnviosFijaLaVentanaSoloLaPrimeraVez() {
        when(valores.increment("mfa:envios:" + usuario)).thenReturn(1L, 2L);

        assertThat(almacen.registrarEnvio(usuario, Duration.ofMinutes(15))).isEqualTo(1);
        assertThat(almacen.registrarEnvio(usuario, Duration.ofMinutes(15))).isEqualTo(2);
        verify(redis).expire("mfa:envios:" + usuario, Duration.ofMinutes(15));
    }

    @Test
    void consumirSoloDevuelveTrueAQuienBorroElCodigo() {
        RedisAlmacenMfa retiro = new RedisAlmacenMfa(redis, "otp:retiro");
        when(redis.delete("otp:retiro:" + usuario)).thenReturn(true, false);

        assertThat(retiro.consumir(usuario)).isTrue();
        assertThat(retiro.consumir(usuario)).isFalse();
        verify(redis, org.mockito.Mockito.times(2)).delete("otp:retiro:intentos:" + usuario);
    }
}
