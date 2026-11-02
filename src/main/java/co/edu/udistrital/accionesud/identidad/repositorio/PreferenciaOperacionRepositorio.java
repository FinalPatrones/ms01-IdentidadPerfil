package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PreferenciaOperacionRepositorio extends JpaRepository<PreferenciaOperacion, UUID> {
}
