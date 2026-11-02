package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio.DatosParaBroker;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Respuesta de {@code GET /interno/usuarios/{id}/datos-broker} (solo red backend,
 * para ms05). Usa los nombres del dominio; ms05 los traduce a la Broker API.
 */
public record RespuestaDatosBroker(
        UUID usuarioId, String estado, Contacto contacto, Identidad identidad,
        DatosBroker.Declaraciones declaraciones, List<Acuerdo> acuerdos) {

    public static RespuestaDatosBroker de(DatosParaBroker fuente) {
        Usuario usuario = fuente.usuario();
        DatosBroker datos = fuente.datos();
        DatosBroker.Identificacion id = fuente.identificacion();
        return new RespuestaDatosBroker(
            usuario.getId(), usuario.getEstado().name(),
            new Contacto(usuario.getCorreo(), usuario.getTelefono(), datos.direccion()),
            new Identidad(
                usuario.getNombre(), usuario.getApellido(), id.fechaNacimiento(), id.tipoDocumento().name(),
                id.numeroDocumento(), id.paisCiudadania(), id.paisNacimiento(), id.paisResidenciaFiscal(),
                datos.getOrigenFondos().stream().map(OrigenFondos::name).sorted().toList()),
            datos.declaraciones(),
            fuente.acuerdos().stream().map(Acuerdo::de).toList());
    }

    @Override
    public String toString() {
        return "RespuestaDatosBroker[usuarioId=" + usuarioId + "]";
    }

    /** Correo, teléfono (E.164) y dirección. */
    public record Contacto(String correo, String telefono, DatosBroker.Direccion direccion) {

        @Override
        public String toString() {
            return "Contacto[correo=" + correo + "]";
        }
    }

    /** Identidad de la persona. */
    public record Identidad(
            String nombre, String apellido, LocalDate fechaNacimiento, String tipoDocumento, String numeroDocumento,
            String paisCiudadania, String paisNacimiento, String paisResidenciaFiscal, List<String> origenFondos) {

        @Override
        public String toString() {
            return "Identidad[tipoDocumento=" + tipoDocumento + "]";
        }
    }

    /** Acuerdo firmado: fecha e IP puestas por ms01. */
    public record Acuerdo(String acuerdo, String version, Instant firmadoEn, String ip) {

        static Acuerdo de(AceptacionAcuerdo aceptacion) {
            return new Acuerdo(
                aceptacion.getAcuerdo(), aceptacion.getVersion(), aceptacion.getFirmadoEn(), aceptacion.getIp());
        }
    }
}
