package co.edu.udistrital.accionesud.identidad.servicio;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Reglas que no caben en Bean Validation (p. ej. la edad mínima); se responde 400 con {@code errores}. */
public class DatosRegistroInvalidosException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Map<String, String> errores;

    public DatosRegistroInvalidosException(Map<String, String> errores) {
        super("Datos inválidos");
        this.errores = Collections.unmodifiableMap(new TreeMap<>(errores));
    }

    public Map<String, String> getErrores() {
        return errores;
    }
}
