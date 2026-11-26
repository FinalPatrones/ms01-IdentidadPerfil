package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos de contacto para que ms08 avise al usuario por su canal preferido (S5-02).
 * ms08 los replica de {@code UsuarioRegistrado}; los pide aquí cuando no los tiene
 * (usuarios anteriores a su consumidor) o cuando cambian.
 */
@Service
public class ContactoServicio {

    private static final List<EstadoUsuario> ESTADOS_CON_SESION =
        List.of(EstadoUsuario.ACTIVO, EstadoUsuario.OPERACIONES_RESTRINGIDAS);

    private final UsuarioRepositorio usuarios;

    public ContactoServicio(UsuarioRepositorio usuarios) {
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public Contacto obtener(UUID usuarioId) {
        Usuario u = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        return contacto(u);
    }

    /**
     * Contactos del personal interno con alguno de los roles (AUD-312): ms08 avisa a los
     * administradores y oficiales de cumplimiento de una anomalía o un caso de fraude. Solo
     * usuarios que pueden iniciar sesión; un usuario con dos de los roles aparece una vez.
     */
    @Transactional(readOnly = true)
    public List<Contacto> conRoles(Collection<Rol> roles) {
        Map<UUID, Contacto> unicos = EnumSet.copyOf(roles).stream()
            .flatMap(rol -> usuarios.conRol(rol, ESTADOS_CON_SESION).stream())
            .collect(Collectors.toMap(Usuario::getId, ContactoServicio::contacto, (a, b) -> a, LinkedHashMap::new));
        return List.copyOf(unicos.values());
    }

    private static Contacto contacto(Usuario u) {
        return new Contacto(u.getId(), u.getNombre(), u.getCorreo(), u.getTelefono());
    }

    /** Dato personal: {@link #toString()} no lo expone en logs. */
    public record Contacto(UUID usuarioId, String nombre, String correo, String telefono) {

        @Override
        public String toString() {
            return "Contacto[usuarioId=" + usuarioId + "]";
        }
    }
}
