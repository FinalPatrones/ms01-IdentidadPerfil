package co.edu.udistrital.accionesud.identidad.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;

class OpenApiConfigTest {

    private final OpenAPI documentacion = new OpenApiConfig().documentacionMs01();

    @Test
    void publicaLosServidoresDeInf01YDirecto() {
        assertThat(documentacion.getServers()).extracting(Server::getUrl).containsExactly("/api", "/");
        assertThat(documentacion.getInfo().getTitle()).contains("ms01");
    }

    @Test
    void declaraElJwtComoBearer() {
        SecurityScheme jwt = documentacion.getComponents().getSecuritySchemes().get(OpenApiConfig.JWT);
        assertThat(jwt.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(jwt.getScheme()).isEqualTo("bearer");
        assertThat(jwt.getBearerFormat()).isEqualTo("JWT");
    }

    @Test
    void agrupaPorFrenteConElInternoAlFinal() {
        assertThat(documentacion.getTags()).extracting(Tag::getName).containsExactly(
            OpenApiConfig.TAG_REGISTRO, OpenApiConfig.TAG_AUTENTICACION, OpenApiConfig.TAG_CONTRASENA,
            OpenApiConfig.TAG_PERFIL, OpenApiConfig.TAG_PREFERENCIAS, OpenApiConfig.TAG_ADMINISTRACION,
            OpenApiConfig.TAG_INTERNO);
    }
}
