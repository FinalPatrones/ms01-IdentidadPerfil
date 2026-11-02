package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificacionRepositorio extends JpaRepository<CertificacionComisionista, UUID> {
}
