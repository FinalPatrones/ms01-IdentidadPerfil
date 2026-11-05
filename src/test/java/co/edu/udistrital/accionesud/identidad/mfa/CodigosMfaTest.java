package co.edu.udistrital.accionesud.identidad.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CodigosMfaTest {

    private final UUID usuario = UUID.randomUUID();

    @Test
    void generaCodigosDeSeisDigitos() {
        CodigosMfa codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String codigo = codigos.generar();
            assertThat(codigo).matches("\\d{6}");
            vistos.add(codigo);
        }
        assertThat(vistos).hasSizeGreaterThan(150);
    }

    @Test
    void elHashNoContieneElCodigoYDependeDelUsuario() {
        CodigosMfa codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        String hash = codigos.hash(usuario, "123456");

        assertThat(hash).hasSize(64).doesNotContain("123456");
        assertThat(codigos.hash(usuario, "123456")).isEqualTo(hash);
        assertThat(codigos.hash(UUID.randomUUID(), "123456")).isNotEqualTo(hash);
    }

    @Test
    void coincideSoloConElCodigoCorrecto() {
        CodigosMfa codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        String hash = codigos.hash(usuario, "123456");

        assertThat(codigos.coincide(usuario, "123456", hash)).isTrue();
        assertThat(codigos.coincide(usuario, "123457", hash)).isFalse();
    }

    @Test
    void elHashConContextoSoloCoincideConElMismoContexto() {
        CodigosMfa codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        String hash = codigos.hash(usuario, "123456", "RETIRO:USD:150.00");

        assertThat(codigos.coincide(usuario, "123456", "RETIRO:USD:150.00", hash)).isTrue();
        assertThat(codigos.coincide(usuario, "123456", "RETIRO:USD:150.01", hash)).isFalse();
        assertThat(codigos.coincide(usuario, "123456", "DEPOSITO:USD:150.00", hash)).isFalse();
        // Un código de operación nunca vale como código del login, ni al revés.
        assertThat(codigos.coincide(usuario, "123456", hash)).isFalse();
        assertThat(hash).doesNotContain("123456");
    }

    @Test
    void laPimientaCambiaElHash() {
        CodigosMfa a = new CodigosMfa(Fixtures.propiedades("una"));
        CodigosMfa b = new CodigosMfa(Fixtures.propiedades("otra"));

        assertThat(a.hash(usuario, "123456")).isNotEqualTo(b.hash(usuario, "123456"));
    }

    @Test
    void sinPimientaConfiguradaUsaUnaAleatoria() {
        CodigosMfa a = new CodigosMfa(Fixtures.propiedades(""));
        CodigosMfa b = new CodigosMfa(Fixtures.propiedades(" "));

        assertThat(a.hash(usuario, "123456")).isNotEqualTo(b.hash(usuario, "123456"));
    }
}
