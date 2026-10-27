package co.edu.udistrital.accionesud.identidad;

import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import java.time.Duration;
import java.time.Instant;

/** Datos de prueba compartidos. */
public final class Fixtures {

    public static final Instant AHORA = Instant.parse("2026-10-25T15:00:00Z");
    public static final String TELEFONO = "+573001234567";

    private Fixtures() {
    }

    public static PropiedadesMs01 propiedades() {
        return propiedades("");
    }

    public static PropiedadesMs01 propiedades(String pimienta) {
        return propiedades(pimienta, "sms");
    }

    public static PropiedadesMs01 propiedades(String pimienta, String canal) {
        return new PropiedadesMs01(
            new PropiedadesMs01.Jwt("acciones-ud-ms01", Duration.ofMinutes(15), ""),
            new PropiedadesMs01.Mfa(Duration.ofMinutes(5), 5, pimienta, canal),
            new PropiedadesMs01.Ms08("http://localhost:3000", Duration.ofSeconds(2)));
    }

    public static Usuario usuario(String hashContrasena) {
        return Usuario.nuevoInversionista("Ana@Ejemplo.com ", " Ana ", "Pérez", TELEFONO, hashContrasena, AHORA);
    }
}
