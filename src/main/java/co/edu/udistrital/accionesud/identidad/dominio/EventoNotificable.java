package co.edu.udistrital.accionesud.identidad.dominio;

/**
 * Eventos que el usuario puede elegir que le notifiquen (HU-12 CA1); coinciden con
 * la tabla {@code evento_notificable} y ms08 los recibe en {@code PreferenciasActualizadas}.
 */
public enum EventoNotificable {
    ORDEN_EJECUTADA,
    ORDEN_RECHAZADA,
    ORDEN_CANCELADA,
    MERCADO_APERTURA,
    MERCADO_CIERRE,
    SALDO_ACTUALIZADO,
    RESUMEN_DIARIO,
    ALERTA_PRECIO
}
