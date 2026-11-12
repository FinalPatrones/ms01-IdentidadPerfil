package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.cifrado.CifradoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Direccion;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.DocumentoProtegido;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Identificacion;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Corrección de los datos que Alpaca rechazó (HU-08 CA3, 12-nov). El usuario ve sus datos
 * actuales (el documento enmascarado), los corrige y ms01 publica
 * {@code DatosBrokerActualizados} (E34) para que ms05 reintente la cuenta. El evento no
 * lleva datos personales: ms05 los vuelve a pedir a {@code /interno/usuarios/{id}/datos-broker}.
 */
@Service
public class CorreccionDatosBrokerServicio {

    public static final String DATOS_BROKER_ACTUALIZADOS = "DatosBrokerActualizados";
    private static final int VISIBLES_DOCUMENTO = 3;

    private final UsuarioRepositorio usuarios;
    private final DatosBrokerRepositorio datosBroker;
    private final PerfilRepositorio perfiles;
    private final OutboxRepositorio outbox;
    private final FabricaEventos eventos;
    private final CifradoDocumento cifrado;
    private final PropiedadesRegistro propiedades;
    private final Clock reloj;

    public CorreccionDatosBrokerServicio(
            UsuarioRepositorio usuarios, DatosBrokerRepositorio datosBroker, PerfilRepositorio perfiles,
            OutboxRepositorio outbox, FabricaEventos eventos, CifradoDocumento cifrado,
            PropiedadesRegistro propiedades, Clock reloj) {
        this.usuarios = usuarios;
        this.datosBroker = datosBroker;
        this.perfiles = perfiles;
        this.outbox = outbox;
        this.eventos = eventos;
        this.cifrado = cifrado;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public VistaDatosBroker obtener(UUID usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        Perfil perfil = perfiles.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
        DatosBroker datos = datosBroker.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        String numero = cifrado.descifrar(datos.getNumeroDocumentoCifrado());
        return new VistaDatosBroker(usuario, perfil, datos, datos.identificacion(enmascarar(numero)));
    }

    /**
     * Guarda la corrección y publica E34 en la misma transacción.
     *
     * @throws CorreccionNoPermitidaException si Alpaca ya abrió la cuenta
     */
    @Transactional
    public VistaDatosBroker corregir(UUID usuarioId, Correccion correccion) {
        Instant ahora = reloj.instant();
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        Perfil perfil = perfiles.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
        if (!perfil.puedeCorregirDatosBroker()) {
            throw new CorreccionNoPermitidaException();
        }
        DatosBroker datos = datosBroker.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        Identificacion identificacion = correccion.identificacion();
        validarEdad(identificacion.fechaNacimiento(), LocalDate.ofInstant(ahora, ZoneOffset.UTC));
        DocumentoProtegido documento = documentoNuevo(usuarioId, identificacion);

        usuario.corregirNombre(correccion.nombre(), correccion.apellido(), ahora);
        datos.corregir(identificacion, documento, correccion.direccion());
        perfil.marcarCorreccionEnviada(ahora);
        usuarios.save(usuario);
        datosBroker.save(datos);
        perfiles.save(perfil);
        outbox.save(eventos.nuevo(DATOS_BROKER_ACTUALIZADOS, "Usuario", usuarioId,
            Map.of("usuarioId", usuarioId.toString()), ahora));
        String numero = cifrado.descifrar(datos.getNumeroDocumentoCifrado());
        return new VistaDatosBroker(usuario, perfil, datos, datos.identificacion(enmascarar(numero)));
    }

    /** {@code null} si el número viene vacío (no cambia); si cambia, valida que sea único. */
    private DocumentoProtegido documentoNuevo(UUID usuarioId, Identificacion identificacion) {
        String numero = identificacion.numeroDocumento();
        if (numero == null || numero.isBlank()) {
            return null;
        }
        TipoDocumento tipo = identificacion.tipoDocumento();
        DocumentoProtegido documento = new DocumentoProtegido(cifrado.cifrar(numero), cifrado.huella(tipo, numero));
        if (datosBroker.existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(tipo, documento.huella(), usuarioId)) {
            throw new DocumentoYaRegistradoException();
        }
        return documento;
    }

    private void validarEdad(LocalDate nacimiento, LocalDate hoy) {
        if (nacimiento.plusYears(propiedades.edadMinima()).isAfter(hoy)) {
            throw new DatosRegistroInvalidosException(Map.of(
                "identificacion.fechaNacimiento", "debe ser mayor de " + propiedades.edadMinima() + " años"));
        }
    }

    /** {@code 1029384756} → {@code *******756}. */
    static String enmascarar(String numero) {
        if (numero.length() <= VISIBLES_DOCUMENTO) {
            return "*".repeat(numero.length());
        }
        int ocultos = numero.length() - VISIBLES_DOCUMENTO;
        return "*".repeat(ocultos) + numero.substring(ocultos);
    }

    /** Datos corregidos ya validados; {@code numeroDocumento} vacío = no cambia. */
    public record Correccion(String nombre, String apellido, Identificacion identificacion, Direccion direccion) {

        @Override
        public String toString() {
            return "Correccion[***]";
        }
    }

    /** Datos actuales con el documento enmascarado y el estado de la cuenta. */
    public record VistaDatosBroker(Usuario usuario, Perfil perfil, DatosBroker datos, Identificacion identificacion) {

        @Override
        public String toString() {
            return "VistaDatosBroker[usuarioId=" + usuario.getId() + "]";
        }
    }
}
