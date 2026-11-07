package co.edu.udistrital.accionesud.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Spring debe poder crear {@link PropiedadesRegistro} desde {@code ms01.registro.*}. Si se
 * pierde {@code @ConfigurationProperties}, ms01 no arranca (pasó tras el PR de Habeas Data)
 * y las pruebas con Mockito no lo notan; esta sí.
 */
class PropiedadesRegistroTest {

    @Configuration
    @EnableConfigurationProperties(PropiedadesRegistro.class)
    static class Config {
    }

    @Test
    void seEnlazaDesdeMs01Registro() {
        new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                "ms01.registro.version-acuerdo-cliente=alpaca-customer-agreement-2026-10",
                "ms01.registro.version-habeas-datos=acciones-ud-habeas-datos-2026-11",
                "ms01.registro.edad-minima=18",
                "ms01.registro.envios-maximos=5",
                "ms01.registro.ventana-envios=15m")
            .run(contexto -> {
                assertThat(contexto).hasNotFailed();
                PropiedadesRegistro p = contexto.getBean(PropiedadesRegistro.class);
                assertThat(p.versionHabeasDatos()).isEqualTo("acciones-ud-habeas-datos-2026-11");
                assertThat(p.edadMinima()).isEqualTo(18);
                assertThat(p.ventanaEnvios()).isEqualTo(Duration.ofMinutes(15));
            });
    }
}
