package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Chat de Telegram vinculado a un usuario. Es un dato personal: no va a los logs. */
@Entity
@Table(name = "usuario_telegram")
public class UsuarioTelegram {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "chat_id", nullable = false, length = 20)
    private String chatId;

    @Column(name = "vinculado_en", nullable = false)
    private Instant vinculadoEn;

    /** Requerido por JPA. */
    protected UsuarioTelegram() {
    }

    public UsuarioTelegram(UUID usuarioId, String chatId, Instant vinculadoEn) {
        this.usuarioId = usuarioId;
        this.chatId = chatId;
        this.vinculadoEn = vinculadoEn;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getChatId() {
        return chatId;
    }

    public Instant getVinculadoEn() {
        return vinculadoEn;
    }
}
