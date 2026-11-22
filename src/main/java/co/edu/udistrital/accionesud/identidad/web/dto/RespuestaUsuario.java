package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.VistaAvatar;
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
        String estado, Instant creadoEn, boolean premium, PerfilBursatil perfil, RespuestaAvatar avatar,
        SincronizacionBroker sincronizacionBroker) {

    public static RespuestaUsuario de(VistaUsuario vista) {
        return de(vista, null);
    }

    /** Con el avatar (AUD-232); sin él, el campo no aparece. */
    public static RespuestaUsuario de(VistaUsuario vista, VistaAvatar avatar) {
        Usuario usuario = vista.usuario();
        Perfil perfil = vista.perfil();
        return new RespuestaUsuario(
            usuario.getId(), usuario.getCorreo(), usuario.getNombre(), usuario.getApellido(), usuario.getTelefono(),
            usuario.getRoles().stream().map(Rol::name).sorted().toList(), usuario.getEstado().name(),
            usuario.getCreadoEn(), vista.premium(), perfil == null ? null : new PerfilBursatil(
                perfil.getNivel().name(), perfil.getPremiumHasta(), perfil.getCuentaBrokerEstado(),
                rechazoDe(perfil), List.copyOf(perfil.getInteresesMercado()),
                List.copyOf(perfil.getInteresesSector())), RespuestaAvatar.de(avatar),
            usuario.getSincronizacionBrokerEstado() == null ? null : new SincronizacionBroker(
                usuario.getVersionDatos(), usuario.getSincronizacionBrokerEstado().name(),
                usuario.getSincronizacionBrokerMotivo(), usuario.getSincronizacionBrokerFecha()));
    }

    /** El dato local no se da por aplicado en Alpaca hasta recibir SINCRONIZADO (UI-PUB-04). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SincronizacionBroker(int versionDatos, String estado, String motivo, Instant fecha) {

        @Override
        public String toString() {
            return "SincronizacionBroker[versionDatos=" + versionDatos + ", estado=" + estado + "]";
        }
    }

    private static RechazoCuenta rechazoDe(Perfil perfil) {
        if (!Perfil.RECHAZADA.equals(perfil.getCuentaBrokerEstado())) {
            return null;
        }
        return new RechazoCuenta(perfil.getCuentaBrokerMotivo(), List.copyOf(perfil.getCuentaBrokerCampos()),
            perfil.isCuentaBrokerInterno());
    }

    /**
     * Nivel, premium hasta, estado de la cuenta en Alpaca (de ms05), el rechazo si lo hubo e
     * intereses. {@code cuentaBrokerEstado} puede ser también {@code CORRECCION_ENVIADA}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PerfilBursatil(
            String nivelExperiencia, Instant premiumHasta, String cuentaBrokerEstado,
            RechazoCuenta cuentaBrokerRechazo, List<String> interesesMercado, List<String> interesesSector) {
    }

    /** Por qué Alpaca rechazó la cuenta y qué corregir en {@code PUT /usuarios/me/datos-broker}. */
    public record RechazoCuenta(String motivo, List<String> campos, boolean interno) {
    }
}
