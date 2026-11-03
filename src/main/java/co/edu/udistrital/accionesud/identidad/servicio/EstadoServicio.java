package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cambio de estado del usuario por administración (HU-09) o por cumplimiento
 * (eventos de ms09). Publica {@code UsuarioEstadoCambiado} (E03, {@code /critico}) y
 * revoca los access tokens para que el siguiente lleve el estado nuevo; si la
 * cuenta queda INACTIVO también cierra sus refresh tokens.
 */
@Service
public class EstadoServicio {

    public static final String EVENTO_ESTADO = "UsuarioEstadoCambiado";

    private final UsuarioRepositorio usuarios;
    private final OutboxRepositorio outbox;
    private final FabricaEventos eventos;
    private final SesionServicio sesiones;
    private final Clock reloj;

    public EstadoServicio(UsuarioRepositorio usuarios, OutboxRepositorio outbox, FabricaEventos eventos,
            SesionServicio sesiones, Clock reloj) {
        this.usuarios = usuarios;
        this.outbox = outbox;
        this.eventos = eventos;
        this.sesiones = sesiones;
        this.reloj = reloj;
    }

    /**
     * @param actorId administrador que hizo el cambio; {@code null} si viene de un evento
     * @return falso si el usuario ya estaba en ese estado (no se publica nada)
     */
    @Transactional
    public boolean cambiar(Usuario usuario, EstadoUsuario nuevo, String motivo, UUID actorId) {
        if (usuario.getEstado() == nuevo) {
            return false;
        }
        Instant ahora = reloj.instant();
        EstadoUsuario anterior = usuario.cambiarEstado(nuevo, ahora);
        usuarios.save(usuario);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("usuarioId", usuario.getId().toString());
        datos.put("estadoAnterior", anterior.name());
        datos.put("estadoNuevo", nuevo.name());
        datos.put("motivo", motivo);
        datos.put("actorId", actorId == null ? null : actorId.toString());
        outbox.save(eventos.nuevo(EVENTO_ESTADO, "Usuario", usuario.getId(), datos, ahora));
        if (nuevo == EstadoUsuario.INACTIVO) {
            sesiones.revocarTodas(usuario);
        } else {
            sesiones.invalidarAccesos(usuario);
        }
        return true;
    }
}
