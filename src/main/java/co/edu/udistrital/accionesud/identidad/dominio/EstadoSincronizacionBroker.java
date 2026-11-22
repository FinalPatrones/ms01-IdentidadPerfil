package co.edu.udistrital.accionesud.identidad.dominio;

/** Resultado de sincronizar una edición de identificación, independiente de la apertura de cuenta. */
public enum EstadoSincronizacionBroker {
    PENDIENTE,
    SINCRONIZADO,
    RECHAZADO
}
