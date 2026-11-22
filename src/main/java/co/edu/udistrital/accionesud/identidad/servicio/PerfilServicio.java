package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos del usuario autenticado (HU-13 · RF-57 · CU-34): consulta, nivel bursátil
 * e intereses. IdentificacionServicio coordina la edición de identificación y dirección
 * con ms05 (S6-36: HU-08 CA3 del backlog / HU-05 CA3 de la especificación).
 */
@Service
public class PerfilServicio {

    private final UsuarioRepositorio usuarios;
    private final PerfilRepositorio perfiles;
    private final PreferenciasServicio preferencias;
    private final Clock reloj;

    public PerfilServicio(
            UsuarioRepositorio usuarios, PerfilRepositorio perfiles, PreferenciasServicio preferencias, Clock reloj) {
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.preferencias = preferencias;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public VistaUsuario obtener(UUID usuarioId) {
        Usuario usuario = buscar(usuarioId);
        return new VistaUsuario(usuario, perfiles.findById(usuarioId).orElse(null), reloj.instant());
    }

    /**
     * Solo los inversionistas tienen perfil bursátil; los internos reciben 409. Publica E02 con el
     * nivel nuevo para que ms10 lo refleje en los tipos de usuario de la junta (escenario 9).
     */
    @Transactional
    public VistaUsuario cambiarNivel(UUID usuarioId, NivelExperiencia nivel) {
        Usuario usuario = buscar(usuarioId);
        Perfil perfil = perfiles.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
        Instant ahora = reloj.instant();
        perfil.cambiarNivel(nivel, ahora);
        perfiles.save(perfil);
        preferencias.publicar(usuario, preferencias.notificaciones(usuario), perfil, ahora);
        return new VistaUsuario(usuario, perfil, ahora);
    }

    @Transactional(readOnly = true)
    public Perfil intereses(UUID usuarioId) {
        buscar(usuarioId);
        return perfiles.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
    }

    /** Reemplaza los intereses y publica E02 para que ms08 y ms10 ajusten el dashboard (HU-13 CA1). */
    @Transactional
    public Perfil reemplazarIntereses(UUID usuarioId, Set<String> mercados, Set<String> sectores) {
        Usuario usuario = buscar(usuarioId);
        Perfil perfil = perfiles.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
        Instant ahora = reloj.instant();
        perfil.reemplazarIntereses(mercados, sectores, ahora);
        perfiles.save(perfil);
        preferencias.publicar(usuario, preferencias.notificaciones(usuario), perfil, ahora);
        return perfil;
    }

    private Usuario buscar(UUID usuarioId) {
        return usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
    }

    /** Usuario con su perfil ({@code null} en los usuarios internos) y el instante de la consulta. */
    public record VistaUsuario(Usuario usuario, Perfil perfil, Instant consultadoEn) {

        public boolean premium() {
            return perfil != null && perfil.esPremium(consultadoEn);
        }
    }
}
