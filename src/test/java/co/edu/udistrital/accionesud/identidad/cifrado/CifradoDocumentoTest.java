package co.edu.udistrital.accionesud.identidad.cifrado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CifradoDocumentoTest {

    private final CifradoDocumento cifrado = new CifradoDocumento("secreto", false);

    @Test
    void cifraConIvAleatorioYDescifraIgual() {
        String uno = cifrado.cifrar(" ab12345 ");
        String otro = cifrado.cifrar("AB12345");

        assertThat(uno).isNotEqualTo(otro).doesNotContain("12345");
        assertThat(cifrado.descifrar(uno)).isEqualTo("AB12345");
    }

    @Test
    void laHuellaEsDeterministaPorTipoYNumero() {
        assertThat(cifrado.huella(TipoDocumento.CC, " 1012 ")).isEqualTo(cifrado.huella(TipoDocumento.CC, "1012"))
            .hasSize(64);
        assertThat(cifrado.huella(TipoDocumento.CE, "1012")).isNotEqualTo(cifrado.huella(TipoDocumento.CC, "1012"));
    }

    @Test
    void otroSecretoNoDescifraNiDaLaMismaHuella() {
        CifradoDocumento otro = new CifradoDocumento("otro-secreto", false);
        String guardado = cifrado.cifrar("1012");

        assertThatThrownBy(() -> otro.descifrar(guardado)).isInstanceOf(IllegalStateException.class);
        assertThat(otro.huella(TipoDocumento.CC, "1012")).isNotEqualTo(cifrado.huella(TipoDocumento.CC, "1012"));
    }

    @Test
    void sinSecretoNoArrancaSalvoConLlaveTemporal() {
        assertThatThrownBy(() -> new CifradoDocumento(" ", false)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("SECRET_APP");
        CifradoDocumento temporal = new CifradoDocumento(null, true);
        assertThat(temporal.descifrar(temporal.cifrar("1012"))).isEqualTo("1012");
    }

    @Test
    @SuppressWarnings({"PMD.CloseResource", "PMD.CheckResultSet"}) // Son dobles de JDBC, no recursos reales.
    void laMigracionV4CifraLasFilasEnClaro() throws Exception {
        MigracionCifrarDocumentos migracion = new MigracionCifrarDocumentos(cifrado);
        Context contexto = mock(Context.class);
        Connection conexion = mock(Connection.class);
        PreparedStatement consulta = mock(PreparedStatement.class);
        PreparedStatement actualizacion = mock(PreparedStatement.class);
        ResultSet filas = mock(ResultSet.class);
        UUID id = UUID.randomUUID();
        when(contexto.getConnection()).thenReturn(conexion);
        when(conexion.prepareStatement(anyString())).thenReturn(consulta, actualizacion);
        when(consulta.executeQuery()).thenReturn(filas);
        when(filas.next()).thenReturn(true, false);
        when(filas.getString("numero_documento")).thenReturn("80123456");
        when(filas.getString("tipo_documento")).thenReturn("CC");
        when(filas.getObject("usuario_id", UUID.class)).thenReturn(id);

        migracion.migrate(contexto);

        ArgumentCaptor<String> valor = ArgumentCaptor.forClass(String.class);
        verify(actualizacion).setString(org.mockito.ArgumentMatchers.eq(1), valor.capture());
        assertThat(cifrado.descifrar(valor.getValue())).isEqualTo("80123456");
        verify(actualizacion).setString(2, cifrado.huella(TipoDocumento.CC, "80123456"));
        verify(actualizacion).setObject(3, id);
        verify(actualizacion).executeBatch();
        assertThat(migracion.getVersion().getVersion()).isEqualTo("4");
        assertThat(migracion.getDescription()).isEqualTo("cifrar documentos");
        assertThat(migracion.getChecksum()).isNull();
        assertThat(migracion.canExecuteInTransaction()).isTrue();
    }
}
