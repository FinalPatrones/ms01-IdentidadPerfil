package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.servicio.ComisionistasServicio.Comisionista;
import java.util.UUID;

/** Comisionista del catálogo interno de ms12, con su avatar (AUD-232). */
public record ComisionistaInterno(UUID id, String nombre, String apellido, EstadoUsuario estado,
        CertificacionComisionista.Datos certificacion, String desde, RespuestaAvatar avatar) {

    public static ComisionistaInterno de(Comisionista c, RespuestaAvatar avatar) {
        return new ComisionistaInterno(c.id(), c.nombre(), c.apellido(), c.estado(), c.certificacion(), c.desde(),
            avatar);
    }
}
