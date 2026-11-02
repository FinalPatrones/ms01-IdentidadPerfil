package co.edu.udistrital.accionesud.identidad.mfa;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Segundo almacén de códigos para la recuperación de contraseña
 * ({@code recuperacion:{userId}} en db05). Va aparte del MFA para que un código de
 * recuperación nunca sirva como segundo factor del login, ni al revés.
 */
@Configuration
public class AlmacenesConfig {

    public static final String RECUPERACION = "recuperacion";

    @Bean
    @Qualifier(RECUPERACION)
    AlmacenMfa almacenRecuperacion(StringRedisTemplate redis) {
        return new RedisAlmacenMfa(redis, RECUPERACION);
    }
}
