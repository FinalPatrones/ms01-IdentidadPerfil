package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio.VistaUsuario;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Respuesta de {@code GET/PATCH /usuarios/me}. Sin contraseña ni datos del bróker;
 * {@code perfil} solo existe para los inversionistas.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RespuestaUsuario(
        UUID id, String correo, String nombre, String apellido, String telefono, List<String> roles,
        String estado, Instant creadoEn, boolean premium, PerfilBursatil perfil) {

    public static RespuestaUsuario de(VistaUsuario vista) {
        Usuario usuario = vista.usuario();
        Perfil perfil = vista.perfil();
        return new RespuestaUsuario(
            usuario.getId(), usuario.getCorreo(), usuario.getNombre(), usuario.getApellido(), usuario.getTelefono(),
            usuario.getRoles().stream().map(Rol::name).sorted().toList(), usuario.getEstado().name(),
            usuario.getCreadoEn(), vista.premium(), perfil == null ? null : new PerfilBursatil(
                perfil.getNivel().name(), perfil.getPremiumHasta(), perfil.getCuentaBrokerEstado(),
                List.copyOf(perfil.getInteresesMercado()), List.copyOf(perfil.getInteresesSector())));
    }

    /** Nivel, premium hasta, estado de la cuenta en Alpaca (de ms05) e intereses. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PerfilBursatil(
            String nivelExperiencia, Instant premiumHasta, String cuentaBrokerEstado, List<String> interesesMercado,
            List<String> interesesSector) {
    }
}
