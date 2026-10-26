package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Respuesta 201 de {@code POST /auth/registro}. Nunca incluye la contraseña ni su hash. */
public record RespuestaRegistro(
        UUID id, String correo, String nombre, String apellido, List<String> roles, String estado,
        Instant creadoEn) {

    public static RespuestaRegistro de(Usuario usuario) {
        return new RespuestaRegistro(
            usuario.getId(), usuario.getCorreo(), usuario.getNombre(), usuario.getApellido(),
            usuario.getRoles().stream().map(Rol::name).sorted().toList(), usuario.getEstado().name(),
            usuario.getCreadoEn());
    }
}
