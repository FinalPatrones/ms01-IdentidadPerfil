package co.edu.udistrital.accionesud.identidad.config;

import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * API sin estado: las rutas previas al token son públicas, {@code /admin/**} exige el
 * rol ADMINISTRADOR y el resto un JWT emitido por ms01 (validado con su propia llave
 * pública y la lista de revocación de db05).
 */
@Configuration
public class SeguridadConfig {

    private static final int COSTO_BCRYPT = 12;
    private static final Logger AUDITORIA = LoggerFactory.getLogger("auditoria");

    /** POST públicos de autenticación: no exigen token (y uno vencido en la cabecera se ignora). */
    static final Set<String> AUTENTICACION_PUBLICA = Set.of(
        "/auth/registro", "/auth/registro/verificar", "/auth/registro/reenviar", "/auth/login",
        "/auth/mfa/verificar", "/auth/mfa/reenviar", "/auth/token/refrescar", "/auth/contrasena/recuperar",
        "/auth/contrasena/restablecer");

    @Bean
    SecurityFilterChain filtros(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(peticiones -> peticiones
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json").permitAll()
                .requestMatchers(HttpMethod.POST, AUTENTICACION_PUBLICA.toArray(String[]::new)).permitAll()
                // Solo red backend: inf01 no publica /interno/ (responde 404).
                .requestMatchers("/interno/**").permitAll()
                // Documentación OpenAPI (inf01 decide si se publica; §10 de repositorios/CLAUDE.md).
                .requestMatchers(HttpMethod.GET, "/docs", "/docs/**").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMINISTRADOR")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e.accessDeniedHandler(accesoDenegado()))
            .oauth2ResourceServer(o -> o
                .bearerTokenResolver(resolverToken())
                .jwt(j -> j.jwtAuthenticationConverter(convertidorRoles())));
        return http.build();
    }

    /**
     * En las rutas públicas de autenticación se ignora el {@code Authorization}: un
     * frontend que manda el access token vencido a {@code /auth/token/refrescar}
     * recibiría 401 antes de llegar al refresco.
     */
    static BearerTokenResolver resolverToken() {
        DefaultBearerTokenResolver normal = new DefaultBearerTokenResolver();
        return peticion -> esPublica(peticion) ? null : normal.resolve(peticion);
    }

    static boolean esPublica(HttpServletRequest peticion) {
        String ruta = peticion.getRequestURI().substring(peticion.getContextPath().length());
        return HttpMethod.POST.matches(peticion.getMethod()) && AUTENTICACION_PUBLICA.contains(ruta);
    }

    /** HU-09 CA2: 403 en problem+json y el intento queda en el log de auditoría. */
    static AccessDeniedHandler accesoDenegado() {
        return (peticion, respuesta, excepcion) -> {
            Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
            AUDITORIA.warn("accion=acceso-denegado usuario={} metodo={} ruta={}",
                autenticacion == null ? "anonimo" : autenticacion.getName(), peticion.getMethod(),
                peticion.getRequestURI());
            respuesta.setStatus(HttpStatus.FORBIDDEN.value());
            respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            respuesta.setCharacterEncoding("UTF-8");
            respuesta.getWriter().write(
                "{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,"
                    + "\"detail\":\"No tiene el rol necesario para esta operación\",\"instance\":\""
                    + peticion.getRequestURI().replace("\"", "") + "\"}");
        };
    }

    /** El claim {@code roles} se vuelve ROLE_* para usar hasRole(...). */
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
