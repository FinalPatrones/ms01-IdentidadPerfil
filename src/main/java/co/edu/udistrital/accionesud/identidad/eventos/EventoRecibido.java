package co.edu.udistrital.accionesud.identidad.eventos;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Evento leído de la cola {@code ms01.eventos}: el sobre v1 y el cuerpo completo
 * para que cada manejador lea sus campos (contratos de eventos §1.2).
 */
public record EventoRecibido(UUID eventId, String tipo, Instant ocurridoEn, JsonNode cuerpo) {

    /** Valida el sobre: {@code eventId}, {@code tipo} y {@code ocurridoEn} son obligatorios. */
    public static EventoRecibido de(JsonNode cuerpo) {
        if (cuerpo == null || !cuerpo.isObject()) {
            throw new EventoInvalidoException("el cuerpo no es un objeto JSON");
        }
        UUID id = uuid(cuerpo, "eventId");
        String tipo = texto(cuerpo, "tipo");
        return new EventoRecibido(id, tipo, instante(cuerpo, "ocurridoEn"), cuerpo);
    }

    public UUID uuid(String campo) {
        return uuid(cuerpo, campo);
    }

    public String texto(String campo) {
        return texto(cuerpo, campo);
    }

    /** {@code null} si el campo falta o es nulo. */
    public String textoOpcional(String campo) {
        JsonNode valor = cuerpo.path(campo);
        return valor.isString() ? valor.stringValue() : null;
    }

    public Instant instante(String campo) {
        return instante(cuerpo, campo);
    }

    public int enteroPositivo(String campo) {
        JsonNode valor = cuerpo.path(campo);
        if (!valor.isIntegralNumber() || !valor.canConvertToInt() || valor.intValue() <= 0) {
            throw new EventoInvalidoException("el campo " + campo + " debe ser un entero positivo");
        }
        return valor.intValue();
    }

    /** Arreglo de textos; vacío si el campo falta o es nulo. */
    public List<String> textos(String campo) {
        JsonNode valor = cuerpo.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return List.of();
        }
        if (!valor.isArray()) {
            throw new EventoInvalidoException("el campo " + campo + " debe ser un arreglo");
        }
        List<String> textos = new ArrayList<>();
        for (JsonNode elemento : valor) {
            if (!elemento.isString()) {
                throw new EventoInvalidoException("el campo " + campo + " solo admite textos");
            }
            textos.add(elemento.stringValue());
        }
        return textos;
    }

    /** {@code false} si el campo falta o es nulo. */
    public boolean booleanoOpcional(String campo) {
        JsonNode valor = cuerpo.path(campo);
        return valor.isBoolean() && valor.booleanValue();
    }

    public boolean booleano(String campo) {
        JsonNode valor = cuerpo.path(campo);
        if (!valor.isBoolean()) {
            throw new EventoInvalidoException("falta el campo booleano " + campo);
        }
        return valor.booleanValue();
    }

    private static String texto(JsonNode cuerpo, String campo) {
        JsonNode valor = cuerpo.path(campo);
        if (!valor.isString() || valor.stringValue().isBlank()) {
            throw new EventoInvalidoException("falta el campo " + campo);
        }
        return valor.stringValue();
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        try {
            return UUID.fromString(texto(cuerpo, campo));
        } catch (IllegalArgumentException e) {
            throw new EventoInvalidoException(campo + " no es un UUID", e);
        }
    }

    private static Instant instante(JsonNode cuerpo, String campo) {
        try {
            return Instant.parse(texto(cuerpo, campo));
        } catch (DateTimeParseException e) {
            throw new EventoInvalidoException(campo + " no es una fecha ISO-8601 UTC", e);
        }
    }
}
