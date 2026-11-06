package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.EventoNotificable;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio.PreferenciasNotificacion;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Preferencias de notificación (HU-12). En el PUT, los eventos que no lleguen quedan
 * sin canales; un evento repetido es un error.
 */
public record NotificacionesDto(
        @Schema(accessMode = Schema.AccessMode.READ_ONLY,
            description = "Falso mientras rigen las predeterminadas (todos los eventos por EMAIL)")
        Boolean personalizadas,
        @NotNull @Size(max = 8) List<@NotNull @Valid Item> notificaciones) {

    static final String EVENTOS = "ORDEN_EJECUTADA|ORDEN_RECHAZADA|ORDEN_CANCELADA|MERCADO_APERTURA|"
        + "MERCADO_CIERRE|SALDO_ACTUALIZADO|RESUMEN_DIARIO|ALERTA_PRECIO";
    static final String CANALES = "EMAIL|SMS|WHATSAPP|TELEGRAM";

    public static NotificacionesDto de(PreferenciasNotificacion preferencias) {
        List<Item> items = new ArrayList<>();
        preferencias.porEvento().forEach((evento, canales) -> items.add(
            new Item(evento.name(), canales.stream().map(CanalNotificacion::name).sorted().toList())));
        return new NotificacionesDto(preferencias.personalizadas(), items);
    }

    /**
     * Convierte a mapa por evento.
     *
     * @return {@code null} si hay un evento repetido (lo informa {@link #eventoRepetido()})
     */
    public Map<EventoNotificable, Set<CanalNotificacion>> aMapa() {
        Map<EventoNotificable, Set<CanalNotificacion>> mapa = new EnumMap<>(EventoNotificable.class);
        for (Item item : notificaciones) {
            Set<CanalNotificacion> canales = EnumSet.noneOf(CanalNotificacion.class);
            item.canales().forEach(c -> canales.add(CanalNotificacion.valueOf(c)));
            mapa.put(EventoNotificable.valueOf(item.evento()), canales);
        }
        return mapa;
    }

    /** Copia sin el canal de Telegram: lo que se responde con el canal apagado. */
    public NotificacionesDto sinTelegram() {
        List<Item> items = notificaciones.stream()
            .map(item -> new Item(item.evento(), item.canales().stream()
                .filter(canal -> !CanalNotificacion.TELEGRAM.name().equals(canal))
                .toList()))
            .toList();
        return new NotificacionesDto(personalizadas, items);
    }

    /** Todos los canales elegidos, en cualquier evento. */
    public Set<CanalNotificacion> canalesElegidos() {
        Set<CanalNotificacion> canales = EnumSet.noneOf(CanalNotificacion.class);
        notificaciones.forEach(item -> item.canales().forEach(c -> canales.add(CanalNotificacion.valueOf(c))));
        return canales;
    }

    /** Índice del primer evento repetido, o -1. */
    public int eventoRepetido() {
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < notificaciones.size(); i++) {
            if (!vistos.add(notificaciones.get(i).evento())) {
                return i;
            }
        }
        return -1;
    }

    /** Un evento con los canales por los que llega (vacío = no se notifica). */
    public record Item(
            @Schema(example = "ORDEN_EJECUTADA")
            @NotBlank @Pattern(regexp = EVENTOS, message = "debe ser uno de: " + EVENTOS) String evento,
            @Schema(example = "[\"EMAIL\", \"WHATSAPP\"]")
            @NotNull @Size(max = 4)
            List<@NotNull @Pattern(regexp = CANALES, message = "debe ser uno de: " + CANALES) String> canales) {
    }
}
