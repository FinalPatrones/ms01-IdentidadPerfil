package co.edu.udistrital.accionesud.identidad.dominio;

import java.util.UUID;

/**
 * Evento de dominio (en memoria, no va a RabbitMQ) que Spring Data publica al guardar un
 * usuario nuevo; con él se crea su avatar predeterminado (AUD-232).
 */
public record UsuarioCreado(UUID usuarioId) {
}
