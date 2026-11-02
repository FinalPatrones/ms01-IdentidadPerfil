package co.edu.udistrital.accionesud.identidad.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Documentación OpenAPI de ms01 (convención de {@code repositorios/CLAUDE.md} §10):
 * especificación en {@code /docs/openapi.json} y Swagger UI en {@code /docs/}. En la
 * VPS inf01 la publica como {@code /ms01/docs/} solo por la IP pública, salvo que
 * {@code DOCS_OCULTAR_EN_IP} (Infisical {@code /compartidos}) diga lo contrario.
 */
@Configuration
public class OpenApiConfig implements WebMvcConfigurer {

    /** Nombre del esquema de seguridad que usan los endpoints con JWT. */
    public static final String JWT = "jwt";
    public static final String TAG_AUTENTICACION = "Autenticación";
    public static final String TAG_REGISTRO = "Registro";
    public static final String TAG_INTERNO = "Interno (red backend)";
    public static final String TAG_CONTRASENA = "Contraseña";
    public static final String TAG_PERFIL = "Perfil";
    public static final String TAG_PREFERENCIAS = "Preferencias";
    public static final String TAG_ADMINISTRACION = "Administración";

    @Bean
    OpenAPI documentacionMs01() {
        return new OpenAPI()
            .info(new Info()
                .title("ms01 · Identidad y Perfil")
                .version("v1")
                .description("""
                    Registro, verificación del contacto, inicio de sesión con MFA, sesiones (JWT RS256 y \
                    refresh token rotativo en cookie HttpOnly), perfil, preferencias y administración de \
                    usuarios de Acciones UD. Errores en RFC 9457 (application/problem+json); los 400 traen \
                    `errores` por campo y los 429 la cabecera Retry-After. Contrato completo: contratos.md \
                    del repositorio."""))
            .servers(List.of(
                new Server().url("/api").description("Público, a través de inf01 (/api/<ruta>)"),
                new Server().url("/").description("Directo al servicio (red backend o local)")))
            .components(new Components().addSecuritySchemes(JWT, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                .description("Access token de POST /auth/mfa/verificar")))
            .tags(List.of(
                new Tag().name(TAG_REGISTRO).description("Alta de inversionistas y verificación del teléfono (HU-06)"),
                new Tag().name(TAG_AUTENTICACION).description("Login en dos pasos, sesión (JWT y refresh), JWKS"),
                new Tag().name(TAG_CONTRASENA).description("Recuperación de la contraseña con código (HU-11)"),
                new Tag().name(TAG_PERFIL).description("Datos, nivel, intereses y contraseña del usuario (HU-13)"),
                new Tag().name(TAG_PREFERENCIAS).description(
                    "Notificaciones, visualización y operación (HU-12, HU-14, HU-15)"),
                new Tag().name(TAG_ADMINISTRACION).description(
                    "Usuarios internos, roles y estado (HU-09). Solo ADMINISTRADOR."),
                new Tag().name(TAG_INTERNO).description(
                    "Solo existe en la red backend: inf01 responde 404 a /interno/. No lleva JWT.")));
    }

    /** {@code /docs} y {@code /docs/} llevan a la UI (con el prefijo de inf01 si lo hay). */
    @Override
    public void addViewControllers(ViewControllerRegistry registro) {
        registro.addRedirectViewController("/docs", "/docs/index.html");
        registro.addRedirectViewController("/docs/", "/docs/index.html");
    }
}
