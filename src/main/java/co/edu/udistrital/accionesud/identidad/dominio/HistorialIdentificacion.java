package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Instantánea inmutable de una edición; el número de documento está cifrado en ambos mapas. */
@Entity
@Table(name = "historial_identificacion")
public class HistorialIdentificacion {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "version_datos", nullable = false)
    private int versionDatos;

    @Column(nullable = false)
    private String origen;

    @Column(name = "ocurrido_en", nullable = false)
    private Instant ocurridoEn;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> anteriores;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> nuevos;

    protected HistorialIdentificacion() {
    }

    public HistorialIdentificacion(UUID usuarioId, int versionDatos, String origen, Instant ocurridoEn,
            Map<String, String> anteriores, Map<String, String> nuevos) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.versionDatos = versionDatos;
        this.origen = origen;
        this.ocurridoEn = ocurridoEn;
        this.anteriores = Map.copyOf(anteriores);
        this.nuevos = Map.copyOf(nuevos);
    }

    public Map<String, String> getNuevos() {
        return Map.copyOf(nuevos);
    }

    public Map<String, String> getAnteriores() {
        return Map.copyOf(anteriores);
    }

    public int getVersionDatos() {
        return versionDatos;
    }

    public String getOrigen() {
        return origen;
    }

    @Override
    public String toString() {
        return "HistorialIdentificacion[usuarioId=" + usuarioId + ", versionDatos=" + versionDatos + "]";
    }
}
