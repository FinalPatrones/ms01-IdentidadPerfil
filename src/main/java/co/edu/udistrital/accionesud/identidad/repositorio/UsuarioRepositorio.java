package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepositorio extends JpaRepository<Usuario, UUID> {

    /** El correo debe llegar normalizado (minúsculas, sin espacios). */
    Optional<Usuario> findByCorreo(String correo);

    boolean existsByCorreo(String correo);
}
