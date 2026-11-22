package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepositorio extends JpaRepository<Usuario, UUID>, JpaSpecificationExecutor<Usuario> {

    /** Serializa ediciones de identificación y respuestas del bróker, incluso en distintas réplicas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Usuario u WHERE u.id = :id")
    Optional<Usuario> bloquearIdentificacion(UUID id);

    /** El correo debe llegar normalizado (minúsculas, sin espacios). */
    Optional<Usuario> findByCorreo(String correo);

    boolean existsByCorreo(String correo);

    /** Cuántos usuarios con el rol están en alguno de los estados (HU-09 CA3: el último administrador). */
    @Query("SELECT COUNT(DISTINCT u) FROM Usuario u JOIN u.roles r WHERE r = :rol AND u.estado IN :estados")
    long contarConRol(Rol rol, Collection<EstadoUsuario> estados);

    /** Usuarios con el rol en alguno de los estados, por nombre (catálogo de comisionistas de ms12). */
    @Query("SELECT DISTINCT u FROM Usuario u JOIN u.roles r WHERE r = :rol AND u.estado IN :estados "
        + "ORDER BY u.nombre, u.apellido")
    List<Usuario> conRol(Rol rol, Collection<EstadoUsuario> estados);
}
