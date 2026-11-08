package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos de contacto para que ms08 avise al usuario por su canal preferido (S5-02).
 * ms08 los replica de {@code UsuarioRegistrado}; los pide aquí cuando no los tiene
 * (usuarios anteriores a su consumidor) o cuando cambian.
 */
@Service
public class ContactoServicio {

    private final UsuarioRepositorio usuarios;

    public ContactoServicio(UsuarioRepositorio usuarios) {
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public Contacto obtener(UUID usuarioId) {
        Usuario u = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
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
