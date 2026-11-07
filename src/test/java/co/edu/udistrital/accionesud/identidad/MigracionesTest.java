package co.edu.udistrital.accionesud.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Dos migraciones con la misma versión tumban ms01 al arrancar ("Found more than one migration
 * with version 6"): pasó al unir Telegram y Habeas Data, ambas V6. Esta prueba lo detecta en el PR.
 */
class MigracionesTest {

    private static final Pattern VERSION = Pattern.compile("^V(\\d+(?:[._]\\d+)*)__.+\\.sql$");

    @Test
    void cadaMigracionTieneUnaVersionUnica() throws IOException {
        Resource[] archivos = new PathMatchingResourcePatternResolver()
            .getResources("classpath*:db/migration/*.sql");
        Map<String, String> porVersion = new HashMap<>();
        List<String> repetidas = new ArrayList<>();
        for (Resource archivo : archivos) {
            String nombre = archivo.getFilename();
            Matcher m = VERSION.matcher(nombre);
            assertThat(m.matches()).as("nombre de migración válido: %s", nombre).isTrue();
            String version = m.group(1).replace('_', '.');
            String anterior = porVersion.put(version, nombre);
            if (anterior != null) {
                repetidas.add(anterior + " y " + nombre);
            }
        }
        assertThat(archivos).isNotEmpty();
        assertThat(repetidas).as("migraciones con la misma versión").isEmpty();
    }
}
