package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Refresh token rotativo. Solo se guarda el SHA-256; el valor viaja en la cookie
 * HttpOnly. {@code reemplazadoPor} encadena la rotación para detectar el reuso.
 */
@Entity
@Table(name = "refresh_token")
public class RefreshToken {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "hash_token", nullable = false)
    private String hashToken;

    @Column(name = "emitido_en", nullable = false)
    private Instant emitidoEn;

    @Column(name = "expira_en", nullable = false)
    private Instant expiraEn;

    @Column(name = "revocado_en")
    private Instant revocadoEn;

    @Column(name = "reemplazado_por")
    private UUID reemplazadoPor;

    /** Requerido por JPA. */
    protected RefreshToken() {
    }

    public RefreshToken(UUID usuarioId, String hashToken, Instant emitidoEn, Instant expiraEn) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.hashToken = hashToken;
        this.emitidoEn = emitidoEn;
        this.expiraEn = expiraEn;
    }

    public boolean vigente(Instant ahora) {
        return revocadoEn == null && expiraEn.isAfter(ahora);
    }

    /** Ya se rotó: si alguien lo vuelve a presentar, el token fue robado o copiado. */
    public boolean fueRotado() {
        return reemplazadoPor != null;
    }

    public void rotar(UUID nuevo, Instant ahora) {
        revocadoEn = ahora;
        reemplazadoPor = nuevo;
    }

    public void revocar(Instant ahora) {
        if (revocadoEn == null) {
            revocadoEn = ahora;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Instant getExpiraEn() {
        return expiraEn;
    }

    public Instant getRevocadoEn() {
        return revocadoEn;
    }
}
