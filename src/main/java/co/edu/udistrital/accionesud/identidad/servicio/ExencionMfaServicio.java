package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuarios de prueba sin verificación en dos pasos (14-nov). El administrador la apaga
 * desde la administración de usuarios:
 * <ul>
 *   <li>el login entrega la sesión sin pedir código ({@link AutenticacionServicio});</li>
 *   <li>los depósitos y retiros no piden código ({@link OtpOperacionServicio});</li>
 *   <li>una cuenta que llenó el registro y no confirmó el código se activa (publica
 *       {@code UsuarioRegistrado} como la verificación normal).</li>
 * </ul>
 * Al volver a exigirla se cierran todas sus sesiones, así que para entrar de nuevo
 * necesita el código. Nadie cambia la suya propia, y cada cambio queda en el log de
 * auditoría.
 */
@Service
public class ExencionMfaServicio {

    private static final Logger AUDITORIA = LoggerFactory.getLogger("auditoria");

    private final UsuarioRepositorio usuarios;
    private final VerificacionContactoServicio verificacion;
    private final SesionServicio sesiones;
    private final Clock reloj;

    public ExencionMfaServicio(
            UsuarioRepositorio usuarios, VerificacionContactoServicio verificacion, SesionServicio sesiones,
            Clock reloj) {
        this.usuarios = usuarios;
        this.verificacion = verificacion;
        this.sesiones = sesiones;
        this.reloj = reloj;
    }

    /**
     * @param exigido {@code false} apaga el código; {@code true} lo vuelve a exigir
     * @throws UsuarioNoEncontradoException si no existe (404)
     * @throws ReglaAdministracionException si es el propio administrador (409)
     */
    @Transactional
    public Usuario cambiar(UUID id, boolean exigido, UUID actorId) {
        Usuario usuario = usuarios.findById(id).orElseThrow(UsuarioNoEncontradoException::new);
        if (usuario.getId().equals(actorId)) {
            throw new ReglaAdministracionException("No puede cambiar su propia verificación en dos pasos");
        }
        boolean exento = !exigido;
        if (exento) {
            verificacion.activarSinCodigo(usuario);
        }
        if (usuario.isMfaExento() == exento) {
            return usuario;
        }
        usuario.eximirMfa(exento, reloj.instant());
        usuarios.save(usuario);
        if (exigido) {
            // Las sesiones abiertas sin código se cierran: la siguiente entrada pide el código.
            sesiones.revocarTodas(usuario);
        }
        AUDITORIA.info("accion={} actor={} usuario={}", exento ? "apagar-mfa" : "exigir-mfa", actorId, usuario.getId());
        return usuario;
    }
}
