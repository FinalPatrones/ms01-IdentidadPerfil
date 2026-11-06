package co.edu.udistrital.accionesud.identidad;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio.SolicitudRegistro;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/** Datos de prueba compartidos (todos ficticios). */
public final class Fixtures {

    public static final Instant AHORA = Instant.parse("2026-10-25T15:00:00Z");
    public static final String TELEFONO = "+573001234567";
    public static final String DOCUMENTO = "1012345678";
    /** IP pública de ejemplo para la firma del acuerdo (ficticia). */
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    public static final String IP = "190.85.10.20";
    /** La que reporta MockMvc cuando no llega X-Real-IP. */
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    public static final String IP_LOCAL = "127.0.0.1";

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

    public static PropiedadesSesion propiedadesSesion() {
        return new PropiedadesSesion(Duration.ofDays(7), "ud_refresh", "/api/auth", true, 5, 20,
            Duration.ofMinutes(15), Duration.ofMinutes(15), Duration.ofSeconds(60));
    }

    /** Lista de revocación vacía: ningún token revocado. */
    public static ListaRevocacion sinRevocaciones() {
        return new ListaRevocacion() {
            @Override
            public void revocarToken(String jti, Duration restante) {
                // Sin efecto en las pruebas.
            }

            @Override
            public boolean tokenRevocado(String jti) {
                return false;
            }

            @Override
            public void fijarVersionMinima(UUID usuarioId, int version, Duration vigencia) {
                // Sin efecto en las pruebas.
            }

            @Override
            public OptionalLong versionMinima(UUID usuarioId) {
                return OptionalLong.empty();
            }
        };
    }

    public static PropiedadesRegistro propiedadesRegistro() {
        return new PropiedadesRegistro("acuerdo-v1", "habeas-v1", 18, 5, Duration.ofMinutes(15));
    }

    /** Inversionista ya verificado (ACTIVO). */
    public static Usuario usuario(String hashContrasena) {
        Usuario usuario = usuarioPendiente(hashContrasena);
        usuario.activar(AHORA);
        return usuario;
    }

    /** Recién registrado: PENDIENTE_VERIFICACION. */
    public static Usuario usuarioPendiente(String hashContrasena) {
        return Usuario.nuevoInversionista("Ana@Ejemplo.com ", " Ana ", "Pérez", TELEFONO, hashContrasena, AHORA);
    }

    public static DatosBroker.Identificacion identificacion(LocalDate nacimiento) {
        return new DatosBroker.Identificacion(TipoDocumento.CC, " " + DOCUMENTO + " ", nacimiento, "COL", "COL", "COL");
    }

    public static DatosBroker.Direccion direccion() {
        return new DatosBroker.Direccion("Calle 40 # 8-50", "Bogotá", "Cundinamarca", "110231", "COL");
    }

    public static SolicitudRegistro solicitud(LocalDate nacimiento) {
        return new SolicitudRegistro(
            "Ana", "Pérez", "Ana@Ejemplo.com", TELEFONO, "Secreta123", identificacion(nacimiento), direccion(),
            new DatosBroker.Declaraciones(false, false, false, false),
            EnumSet.of(OrigenFondos.EMPLEO, OrigenFondos.AHORROS), NivelExperiencia.PRINCIPIANTE,
            Set.of("NASDAQ"), Set.of("TECNOLOGIA"));
    }

    public static SolicitudRegistro solicitud() {
        return solicitud(LocalDate.of(1998, 4, 12));
    }
}
