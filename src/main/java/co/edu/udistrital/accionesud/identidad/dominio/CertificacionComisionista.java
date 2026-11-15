package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Certificación del comisionista (HU-09 CA3): requisito del rol COMISIONISTA. */
@Entity
@Table(name = "certificacion_comisionista")
public class CertificacionComisionista {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(nullable = false)
    private String numero;

    @Column(nullable = false)
    private String entidad;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    @Column(name = "registrado_en", nullable = false)
    private Instant registradoEn;

    @Column(name = "registrado_por", nullable = false)
    private UUID registradoPor;

    /** Requerido por JPA. */
    protected CertificacionComisionista() {
    }

    public CertificacionComisionista(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    public void registrar(Datos datos, UUID administrador, Instant ahora) {
        numero = datos.numero().trim();
        entidad = datos.entidad().trim();
        vigenteHasta = datos.vigenteHasta();
        registradoPor = administrador;
        registradoEn = ahora;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Datos datos() {
        return new Datos(numero, entidad, vigenteHasta);
    }

    public Instant getRegistradoEn() {
        return registradoEn;
    }

    /** Número, entidad certificadora y fecha hasta la que es válida. */
    public record Datos(String numero, String entidad, LocalDate vigenteHasta) {
    }
}
