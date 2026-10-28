package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DatosBrokerRepositorio extends JpaRepository<DatosBroker, UUID> {

    /** El número debe llegar sin espacios a los lados. */
    boolean existsByTipoDocumentoAndNumeroDocumento(TipoDocumento tipoDocumento, String numeroDocumento);
}
