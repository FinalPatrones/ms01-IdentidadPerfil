package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaVisualizacion;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PreferenciaVisualizacionRepositorio extends JpaRepository<PreferenciaVisualizacion, UUID> {
}
