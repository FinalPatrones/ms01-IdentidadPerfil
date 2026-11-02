package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.cifrado.CifradoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Identificacion;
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
    private final CifradoDocumento cifrado;

    public DatosBrokerServicio(
            UsuarioRepositorio usuarios, DatosBrokerRepositorio datosBroker,
            AceptacionAcuerdoRepositorio aceptaciones, CifradoDocumento cifrado) {
        this.usuarios = usuarios;
        this.datosBroker = datosBroker;
        this.aceptaciones = aceptaciones;
        this.cifrado = cifrado;
    }

    @Transactional(readOnly = true)
    public DatosParaBroker obtener(UUID usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        DatosBroker datos = datosBroker.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        return new DatosParaBroker(
            usuario, datos, datos.identificacion(cifrado.descifrar(datos.getNumeroDocumentoCifrado())),
            aceptaciones.findByUsuarioIdOrderByFirmadoEnAsc(usuarioId));
    }

    /** Usuario, datos del bróker (con el documento descifrado) y acuerdos firmados. */
    public record DatosParaBroker(
            Usuario usuario, DatosBroker datos, Identificacion identificacion, List<AceptacionAcuerdo> acuerdos) {

        @Override
        public String toString() {
            return "DatosParaBroker[usuarioId=" + usuario.getId() + "]";
        }
    }
}
