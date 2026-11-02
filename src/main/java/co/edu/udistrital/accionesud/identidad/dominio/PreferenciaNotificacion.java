package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Un evento que llega por un canal (N:M de tres vías, tabla {@code preferencia_notificacion}). */
@Entity
@Table(name = "preferencia_notificacion")
public class PreferenciaNotificacion {

    @EmbeddedId
    private Clave id;

    /** Requerido por JPA. */
    protected PreferenciaNotificacion() {
    }

    public PreferenciaNotificacion(UUID usuarioId, EventoNotificable evento, CanalNotificacion canal) {
        this.id = new Clave(usuarioId, evento, canal);
    }

    public EventoNotificable getEvento() {
        return id.evento;
    }

    public CanalNotificacion getCanal() {
        return id.canal;
    }

    /** Llave compuesta: usuario, evento y canal. */
    @Embeddable
    public static class Clave implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "usuario_id")
        private UUID usuarioId;

        @Enumerated(EnumType.STRING)
        @Column(name = "evento_codigo")
        private EventoNotificable evento;

        @Enumerated(EnumType.STRING)
        @Column(name = "canal_codigo")
        private CanalNotificacion canal;

        /** Requerido por JPA. */
        protected Clave() {
        }

        Clave(UUID usuarioId, EventoNotificable evento, CanalNotificacion canal) {
            this.usuarioId = usuarioId;
            this.evento = evento;
            this.canal = canal;
        }

        public UUID getUsuarioId() {
            return usuarioId;
        }

        @Override
        public boolean equals(Object otro) {
            if (this == otro) {
                return true;
            }
            if (!(otro instanceof Clave clave)) {
                return false;
            }
            return usuarioId.equals(clave.usuarioId) && evento == clave.evento && canal == clave.canal;
        }

        @Override
        public int hashCode() {
            return Objects.hash(usuarioId, evento, canal);
        }
    }
}
