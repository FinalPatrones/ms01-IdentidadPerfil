package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio.Verificacion;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Respuesta de {@code POST /auth/registro} (201, con {@code verificacion}) y de
 * {@code POST /auth/registro/verificar} (200, sin ella). Nunca incluye la
 * contraseña, su hash ni los datos del bróker.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RespuestaRegistro(
        UUID id, String correo, String nombre, String apellido, List<String> roles, String estado,
        Instant creadoEn, Verificacion verificacion) {

    public static RespuestaRegistro de(Usuario usuario) {
        return de(usuario, null);
    }

    public static RespuestaRegistro de(Usuario usuario, Verificacion verificacion) {
        return new RespuestaRegistro(
            usuario.getId(), usuario.getCorreo(), usuario.getNombre(), usuario.getApellido(),
            usuario.getRoles().stream().map(Rol::name).sorted().toList(), usuario.getEstado().name(),
            usuario.getCreadoEn(), verificacion);
    }
}
