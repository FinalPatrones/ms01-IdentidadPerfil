package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.EventoInbox;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InboxRepositorio extends JpaRepository<EventoInbox, UUID> {

    /**
     * Registra el evento si no estaba. Devuelve 0 si ya se había recibido: es una
     * entrega repetida y no se aplica de nuevo.
     */
    @Modifying
    @Query(value = """
        INSERT INTO inbox (event_id, tipo_evento, recibido_en, procesado_en)
        VALUES (:eventId, :tipo, :ahora, :ahora)
        ON CONFLICT (event_id) DO NOTHING""", nativeQuery = true)
    int registrar(UUID eventId, String tipo, Instant ahora);
}
