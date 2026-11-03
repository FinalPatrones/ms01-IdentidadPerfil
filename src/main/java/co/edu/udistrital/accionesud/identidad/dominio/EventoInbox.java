package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Evento ya recibido de inf02 (idempotencia por {@code eventId}). La fila se inserta
 * en la misma transacción que el efecto: una entrega repetida no hace nada.
 */
@Entity
@Table(name = "inbox")
public class EventoInbox {

    @Id
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "tipo_evento", nullable = false)
    private String tipoEvento;

    @Column(name = "recibido_en", nullable = false)
    private Instant recibidoEn;

    @Column(name = "procesado_en")
    private Instant procesadoEn;

    /** Requerido por JPA. */
    protected EventoInbox() {
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getTipoEvento() {
        return tipoEvento;
    }

    public Instant getProcesadoEn() {
        return procesadoEn;
    }

    public Instant getRecibidoEn() {
        return recibidoEn;
    }
}
