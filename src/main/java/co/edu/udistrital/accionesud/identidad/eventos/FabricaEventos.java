package co.edu.udistrital.accionesud.identidad.eventos;

import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Arma la fila del outbox con el sobre v1 de los contratos de eventos
 * ({@code ProyectoFinal/docs/arquitectura/contratos-eventos.md} §1.2): JSON plano con
 * {@code eventId, tipo, version, productor, ocurridoEn} y luego los datos.
 */
@Component
public class FabricaEventos {

    public static final String PRODUCTOR = "ms01";
    public static final int VERSION = 1;

    private final JsonMapper json;

    public FabricaEventos(JsonMapper json) {
        this.json = json;
    }

    public EventoOutbox nuevo(
            String tipo, String agregadoTipo, UUID agregadoId, Map<String, Object> datos, Instant ocurridoEn) {
        UUID idEvento = UUID.randomUUID();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", idEvento.toString());
        payload.put("tipo", tipo);
        payload.put("version", VERSION);
        payload.put("productor", PRODUCTOR);
        payload.put("ocurridoEn", ocurridoEn.toString());
        payload.putAll(datos);
        return new EventoOutbox(idEvento, agregadoTipo, agregadoId, tipo, json.writeValueAsString(payload), ocurridoEn);
    }
}
