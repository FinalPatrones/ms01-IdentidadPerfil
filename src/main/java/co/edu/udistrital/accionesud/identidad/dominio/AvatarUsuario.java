package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Avatar del usuario (tabla {@code usuario_avatar}, 1:1 con {@code usuario}). El color se
 * fija al crear el usuario y no cambia; la foto vigente vive en db21 con nombre versionado
 * ({@code usuarios/{id}/foto-v{n}.png}), así cada versión es inmutable y cacheable.
 */
@Entity
@Table(name = "usuario_avatar")
public class AvatarUsuario {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(nullable = false, length = 7)
    private String color;

    @Column(nullable = false)
    private short paleta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoAvatar tipo;

    @Column(name = "version_foto", nullable = false)
    private int versionFoto;

    @Column(name = "blob_vigente")
    private String blobVigente;

    @Column(length = 64)
    private String sha256;

    @Column(name = "subido_a_blob", nullable = false)
    private boolean subidoABlob;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Requerido por JPA. */
    protected AvatarUsuario() {
    }

    public AvatarUsuario(UUID usuarioId, String color, int paleta, Instant ahora) {
        this.usuarioId = usuarioId;
        this.color = color;
        this.paleta = (short) paleta;
        this.tipo = TipoAvatar.PREDETERMINADO;
        this.actualizadoEn = ahora;
    }

    /** Nombre del blob de la siguiente foto. */
    public String siguienteBlobFoto() {
        return blobFoto(usuarioId, versionFoto + 1);
    }

    /** Deja vigente la foto recién subida; devuelve el blob anterior para borrarlo (o null). */
    public String ponerFoto(String blob, String hash, Instant ahora) {
        String anterior = blobVigente;
        versionFoto++;
        tipo = TipoAvatar.FOTO;
        blobVigente = blob;
        sha256 = hash;
        actualizadoEn = ahora;
        return anterior;
    }

    /** Vuelve al ícono de color; devuelve el blob de la foto que había (o null). */
    @SuppressWarnings("PMD.NullAssignment") // Sin foto, la columna queda NULL (ck_usuario_avatar_foto).
    public String quitarFoto(Instant ahora) {
        String anterior = blobVigente;
        tipo = TipoAvatar.PREDETERMINADO;
        blobVigente = null;
        sha256 = null;
        actualizadoEn = ahora;
        return anterior;
    }

    public void marcarSubido() {
        subidoABlob = true;
    }

    /** Versión que va en la URL ({@code ?v=}): cambia cada vez que cambia la imagen. */
    public String versionUrl() {
        return tipo == TipoAvatar.FOTO ? "f" + versionFoto : "p" + paleta;
    }

    public static String blobPredeterminado(UUID usuarioId, int paleta) {
        return "usuarios/" + usuarioId + "/predeterminado-v" + paleta + ".svg";
    }

    public static String blobFoto(UUID usuarioId, int version) {
        return "usuarios/" + usuarioId + "/foto-v" + version + ".png";
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getColor() {
        return color;
    }

    public int getPaleta() {
        return paleta;
    }

    public TipoAvatar getTipo() {
        return tipo;
    }

    public int getVersionFoto() {
        return versionFoto;
    }

    public String getBlobVigente() {
        return blobVigente;
    }

    public String getSha256() {
        return sha256;
    }

    public boolean isSubidoABlob() {
        return subidoABlob;
    }
}
