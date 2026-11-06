package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Firma de un acuerdo (versión, fecha e IP puestas por el servidor). */
@Entity
@Table(name = "aceptacion_acuerdo")
public class AceptacionAcuerdo {

    /** Acuerdo de cliente del bróker; código de la tabla {@code acuerdo}. */
    public static final String CLIENTE_ALPACA = "CLIENTE_ALPACA";

    /** Código de la aceptación de tratamiento de datos personales. */
    public static final String HABEAS_DATOS = "HABEAS_DATOS";

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "acuerdo_codigo", nullable = false)
    private String acuerdo;

    @Column(nullable = false)
    private String version;

    @Column(name = "firmado_en", nullable = false)
    private Instant firmadoEn;

    @Column(nullable = false)
    private String ip;

    /** Requerido por JPA. */
    protected AceptacionAcuerdo() {
    }

    public AceptacionAcuerdo(UUID usuarioId, String acuerdo, String version, Instant firmadoEn, String ip) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.acuerdo = acuerdo;
        this.version = version;
        this.firmadoEn = firmadoEn;
        this.ip = ip;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getAcuerdo() {
        return acuerdo;
    }

    public String getVersion() {
        return version;
    }

    public Instant getFirmadoEn() {
        return firmadoEn;
    }

    public String getIp() {
        return ip;
    }
}
