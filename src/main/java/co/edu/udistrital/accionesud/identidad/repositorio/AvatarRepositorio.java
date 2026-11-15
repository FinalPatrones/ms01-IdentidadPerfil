package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.AvatarUsuario;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvatarRepositorio extends JpaRepository<AvatarUsuario, UUID> {

    /** Avatares cuyo SVG predeterminado aún no está en db21 (reconciliador). */
    List<AvatarUsuario> findBySubidoABlobFalse(Pageable pagina);
}
