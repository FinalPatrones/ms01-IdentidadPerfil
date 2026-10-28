package co.edu.udistrital.accionesud.identidad.config;

import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * API sin estado: las rutas previas al token son públicas y el resto exige un
 * JWT emitido por ms01 (validado con su propia llave pública).
 */
@Configuration
public class SeguridadConfig {

    private static final int COSTO_BCRYPT = 12;

    @Bean
    SecurityFilterChain filtros(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(peticiones -> peticiones
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json").permitAll()
                .requestMatchers(HttpMethod.POST, "/auth/registro", "/auth/registro/verificar",
                    "/auth/registro/reenviar", "/auth/login", "/auth/mfa/verificar").permitAll()
                // Solo red backend: inf01 no publica /interno/ (responde 404).
                .requestMatchers("/interno/**").permitAll()
                // Documentación OpenAPI (inf01 decide si se publica; §10 de repositorios/CLAUDE.md).
                .requestMatchers(HttpMethod.GET, "/docs", "/docs/**").permitAll()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(convertidorRoles())));
        return http.build();
    }

    /** El claim {@code roles} se vuelve ROLE_* para usar hasRole(...) más adelante. */
    static JwtAuthenticationConverter convertidorRoles() {
        JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName(EmisorTokens.CLAIM_ROLES);
        autoridades.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(autoridades);
        return convertidor;
    }

    @Bean
    PasswordEncoder codificadorContrasenas() {
        return new BCryptPasswordEncoder(COSTO_BCRYPT);
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
