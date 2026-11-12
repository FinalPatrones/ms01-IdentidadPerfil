package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DatosBrokerRepositorio extends JpaRepository<DatosBroker, UUID> {

    /** La huella la calcula {@code CifradoDocumento.huella}. */
    boolean existsByTipoDocumentoAndHuellaDocumento(TipoDocumento tipoDocumento, String huellaDocumento);

    /** El mismo documento en otro usuario (corrección de datos). */
    boolean existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(
        TipoDocumento tipoDocumento, String huellaDocumento, UUID usuarioId);
}
