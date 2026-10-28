package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.AceptacionAcuerdoRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos que ms05 necesita para abrir la cuenta en el bróker. Se leen del primario
 * (db01) porque ms05 los pide justo después de {@code UsuarioRegistrado}.
 */
@Service
public class DatosBrokerServicio {

    private final UsuarioRepositorio usuarios;
    private final DatosBrokerRepositorio datosBroker;
    private final AceptacionAcuerdoRepositorio aceptaciones;

    public DatosBrokerServicio(
            UsuarioRepositorio usuarios, DatosBrokerRepositorio datosBroker,
            AceptacionAcuerdoRepositorio aceptaciones) {
        this.usuarios = usuarios;
        this.datosBroker = datosBroker;
        this.aceptaciones = aceptaciones;
    }

    @Transactional(readOnly = true)
    public DatosParaBroker obtener(UUID usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        DatosBroker datos = datosBroker.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        return new DatosParaBroker(usuario, datos, aceptaciones.findByUsuarioIdOrderByFirmadoEnAsc(usuarioId));
    }

    /** Usuario, datos del bróker y acuerdos firmados. */
    public record DatosParaBroker(Usuario usuario, DatosBroker datos, List<AceptacionAcuerdo> acuerdos) {

        @Override
        public String toString() {
            return "DatosParaBroker[usuarioId=" + usuario.getId() + "]";
        }
    }
}
