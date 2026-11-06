package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.cifrado.CifradoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Declaraciones;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Direccion;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.DocumentoProtegido;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Identificacion;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.AceptacionAcuerdoRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro de inversionistas (S3-05 · RF-01 · CU-08 · HU-06). Guarda en una sola
 * transacción el usuario, los datos que exige el bróker, el perfil con sus
 * intereses y la firma del acuerdo de cliente. La cuenta queda
 * PENDIENTE_VERIFICACION: {@code UsuarioRegistrado} sale cuando se valida el
 * teléfono ({@link VerificacionContactoServicio}).
 */
@Service
public class RegistroServicio {

    private static final String UX_DOCUMENTO = "ux_identificacion_documento";

    private final UsuarioRepositorio usuarios;
    private final DatosBrokerRepositorio datosBroker;
    private final PerfilRepositorio perfiles;
    private final AceptacionAcuerdoRepositorio aceptaciones;
    private final PasswordEncoder codificador;
    private final CifradoDocumento cifrado;
    private final PropiedadesRegistro propiedades;
    private final Clock reloj;

    public RegistroServicio(
            UsuarioRepositorio usuarios, DatosBrokerRepositorio datosBroker, PerfilRepositorio perfiles,
            AceptacionAcuerdoRepositorio aceptaciones, PasswordEncoder codificador, CifradoDocumento cifrado,
            PropiedadesRegistro propiedades, Clock reloj) {
        this.usuarios = usuarios;
        this.datosBroker = datosBroker;
        this.perfiles = perfiles;
        this.aceptaciones = aceptaciones;
        this.codificador = codificador;
        this.cifrado = cifrado;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    /**
     * Crea el usuario sin verificar con todos sus datos.
     *
     * @param ip IP del cliente según inf01 ({@code X-Real-IP}); queda en la firma del acuerdo
     */
    @Transactional
    public Usuario registrar(SolicitudRegistro solicitud, String ip) {
        Instant ahora = reloj.instant();
        validarEdad(solicitud.identificacion().fechaNacimiento(), LocalDate.ofInstant(ahora, ZoneOffset.UTC));
        if (usuarios.existsByCorreo(Usuario.normalizarCorreo(solicitud.correo()))) {
            throw new CorreoYaRegistradoException();
        }
        Identificacion identificacion = solicitud.identificacion();
        DocumentoProtegido documento = new DocumentoProtegido(
            cifrado.cifrar(identificacion.numeroDocumento()),
            cifrado.huella(identificacion.tipoDocumento(), identificacion.numeroDocumento()));
        if (datosBroker.existsByTipoDocumentoAndHuellaDocumento(identificacion.tipoDocumento(), documento.huella())) {
            throw new DocumentoYaRegistradoException();
        }

        Usuario usuario = Usuario.nuevoInversionista(
            solicitud.correo(), solicitud.nombre(), solicitud.apellido(), solicitud.telefono(),
            codificador.encode(solicitud.contrasena()), ahora);
        try {
            usuarios.saveAndFlush(usuario);
            datosBroker.saveAndFlush(new DatosBroker(
                usuario.getId(), identificacion, documento, solicitud.direccion(), solicitud.declaraciones(),
                solicitud.origenFondos()));
        } catch (DataIntegrityViolationException e) {
            // Dos registros simultáneos con el mismo correo o documento: gana el índice único.
            if (String.valueOf(e.getMessage()).contains(UX_DOCUMENTO)) {
                throw new DocumentoYaRegistradoException(e);
            }
            throw new CorreoYaRegistradoException(e);
        }
        perfiles.save(new Perfil(
            usuario.getId(), solicitud.nivel(), solicitud.interesesMercado(), solicitud.interesesSector(), ahora));
        aceptaciones.save(new AceptacionAcuerdo(
            usuario.getId(), AceptacionAcuerdo.CLIENTE_ALPACA, propiedades.versionAcuerdoCliente(), ahora, ip));
        aceptaciones.save(new AceptacionAcuerdo(
            usuario.getId(), AceptacionAcuerdo.HABEAS_DATOS, propiedades.versionHabeasDatos(), ahora, ip));
        return usuario;
    }

    private void validarEdad(LocalDate nacimiento, LocalDate hoy) {
        if (nacimiento.plusYears(propiedades.edadMinima()).isAfter(hoy)) {
            throw new DatosRegistroInvalidosException(Map.of(
                "identificacion.fechaNacimiento", "debe ser mayor de " + propiedades.edadMinima() + " años"));
        }
    }

    /** Datos de entrada ya validados por la capa web; el acuerdo ya se aceptó. */
    public record SolicitudRegistro(
            String nombre, String apellido, String correo, String telefono, String contrasena,
            Identificacion identificacion, Direccion direccion, Declaraciones declaraciones,
            Set<OrigenFondos> origenFondos, NivelExperiencia nivel, Set<String> interesesMercado,
            Set<String> interesesSector) {

        @Override
        public String toString() {
            // Nunca imprimir la contraseña, el documento ni la dirección.
            return "SolicitudRegistro[correo=" + correo + "]";
        }
    }
}
