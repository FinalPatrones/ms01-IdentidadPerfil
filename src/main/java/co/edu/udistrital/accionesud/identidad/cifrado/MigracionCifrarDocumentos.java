package co.edu.udistrital.accionesud.identidad.cifrado;

import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.migration.Context;
import org.flywaydb.core.api.migration.JavaMigration;
import org.springframework.stereotype.Component;

/**
 * Migración V4 de Flyway, en Java porque necesita la llave: cifra los números de
 * documento guardados en claro antes de V3. Spring Boot registra en Flyway los
 * beans {@link JavaMigration}; V5 borra después la columna en claro.
 */
@Component
public class MigracionCifrarDocumentos implements JavaMigration {

    private final CifradoDocumento cifrado;

    public MigracionCifrarDocumentos(CifradoDocumento cifrado) {
        this.cifrado = cifrado;
    }

    @Override
    public MigrationVersion getVersion() {
        return MigrationVersion.fromVersion("4");
    }

    @Override
    public String getDescription() {
        return "cifrar documentos";
    }

    @Override
    public Integer getChecksum() {
        return null;
    }

    @Override
    public boolean canExecuteInTransaction() {
        return true;
    }

    @Override
    public void migrate(Context contexto) throws SQLException {
        Connection conexion = contexto.getConnection();
        try (PreparedStatement consulta = conexion.prepareStatement("""
                SELECT usuario_id, tipo_documento, numero_documento FROM usuario_identificacion
                WHERE numero_documento_cifrado IS NULL""");
             PreparedStatement actualizacion = conexion.prepareStatement("""
                UPDATE usuario_identificacion
                SET numero_documento_cifrado = ?, huella_documento = ?, numero_documento = NULL
                WHERE usuario_id = ?""");
             ResultSet filas = consulta.executeQuery()) {
            while (filas.next()) {
                String numero = filas.getString("numero_documento");
                TipoDocumento tipo = TipoDocumento.valueOf(filas.getString("tipo_documento"));
                actualizacion.setString(1, cifrado.cifrar(numero));
                actualizacion.setString(2, cifrado.huella(tipo, numero));
                actualizacion.setObject(3, filas.getObject("usuario_id", UUID.class));
                actualizacion.addBatch();
            }
            actualizacion.executeBatch();
        }
    }
}
