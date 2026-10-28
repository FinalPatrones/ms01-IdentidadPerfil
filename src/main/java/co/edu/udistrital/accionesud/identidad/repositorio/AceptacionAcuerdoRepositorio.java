package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AceptacionAcuerdoRepositorio extends JpaRepository<AceptacionAcuerdo, UUID> {

    List<AceptacionAcuerdo> findByUsuarioIdOrderByFirmadoEnAsc(UUID usuarioId);
}
