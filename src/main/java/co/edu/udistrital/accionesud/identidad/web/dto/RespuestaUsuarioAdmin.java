package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio.DetalleUsuario;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Usuario en la administración (HU-09); sin contraseña ni datos del bróker. {@code mfaExento}:
 * usuario de prueba al que se le apagó la verificación en dos pasos.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RespuestaUsuarioAdmin(
        UUID id, String correo, String nombre, String apellido, String telefono, List<String> roles, String estado,
        Instant creadoEn, Instant estadoCambiadoEn, CertificacionDto certificacion, boolean mfaExento) {

    public static RespuestaUsuarioAdmin de(Usuario usuario) {
        return de(new DetalleUsuario(usuario, null));
    }

    public static RespuestaUsuarioAdmin de(DetalleUsuario detalle) {
        Usuario usuario = detalle.usuario();
        return new RespuestaUsuarioAdmin(
            usuario.getId(), usuario.getCorreo(), usuario.getNombre(), usuario.getApellido(), usuario.getTelefono(),
            usuario.getRoles().stream().map(Rol::name).sorted().toList(), usuario.getEstado().name(),
            usuario.getCreadoEn(), usuario.getEstadoCambiadoEn(), CertificacionDto.de(detalle.certificacion()),
            usuario.isMfaExento());
    }
}
