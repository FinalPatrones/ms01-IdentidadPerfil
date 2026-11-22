package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.HistorialIdentificacion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistorialIdentificacionRepositorio extends JpaRepository<HistorialIdentificacion, UUID> {

    Optional<HistorialIdentificacion> findByUsuarioIdAndVersionDatos(UUID usuarioId, int versionDatos);
}
