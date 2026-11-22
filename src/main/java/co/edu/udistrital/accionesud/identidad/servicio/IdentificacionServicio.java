package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.cifrado.CifradoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Direccion;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.DocumentoProtegido;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker.Identificacion;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoSincronizacionBroker;
import co.edu.udistrital.accionesud.identidad.dominio.HistorialIdentificacion;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.HistorialIdentificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio.VistaUsuario;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** S6-36 · CU-34 · RF-57: HU-08 CA3 en backlog, HU-05 CA3 en especificación. */
@Service
public class IdentificacionServicio {

    public static final String DATOS_IDENTIFICACION_ACTUALIZADOS = "DatosIdentificacionActualizados";
    public static final String DOCUMENTO = "identificacion.numeroDocumento";

    /** Lista configurable en código; recortar cuando se acuerden los campos admitidos en cuentas activas. */
    public static final Set<String> CAMPOS_MODIFICABLES = Set.of(
        "nombre", "apellido", "identificacion.tipoDocumento", DOCUMENTO, "identificacion.fechaNacimiento",
        "identificacion.paisCiudadania", "identificacion.paisNacimiento", "identificacion.paisResidenciaFiscal",
        "direccion.linea", "direccion.ciudad", "direccion.departamento", "direccion.codigoPostal", "direccion.pais");

    private final UsuarioRepositorio usuarios;
    private final DatosBrokerRepositorio datosBroker;
    private final HistorialIdentificacionRepositorio historial;
    private final OutboxRepositorio outbox;
    private final FabricaEventos eventos;
    private final CifradoDocumento cifrado;
    private final PropiedadesRegistro propiedades;
    private final PerfilServicio perfiles;
    private final Clock reloj;

    public IdentificacionServicio(UsuarioRepositorio usuarios, DatosBrokerRepositorio datosBroker,
            HistorialIdentificacionRepositorio historial, OutboxRepositorio outbox, FabricaEventos eventos,
            CifradoDocumento cifrado, PropiedadesRegistro propiedades, PerfilServicio perfiles, Clock reloj) {
        this.usuarios = usuarios;
        this.datosBroker = datosBroker;
        this.historial = historial;
        this.outbox = outbox;
        this.eventos = eventos;
        this.cifrado = cifrado;
        this.propiedades = propiedades;
        this.perfiles = perfiles;
        this.reloj = reloj;
    }

    /** Guardado local, historial, versión y outbox atómicos. Nunca llama RabbitMQ directamente. */
    @Transactional
    public VistaUsuario actualizar(UUID usuarioId, Map<String, String> cambios, NivelExperiencia nivel) {
        if (!CAMPOS_MODIFICABLES.containsAll(cambios.keySet())) {
            throw new DatosRegistroInvalidosException(Map.of("campos", "hay campos no modificables"));
        }
        Usuario usuario = usuarios.bloquearIdentificacion(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        DatosBroker datos = datosBroker.findById(usuarioId).orElseThrow(PerfilNoDisponibleException::new);
        Map<String, String> anteriores = valores(usuario, datos);
        Map<String, String> nuevos = new TreeMap<>(anteriores);
        nuevos.putAll(cambios);
        Map<String, String> modificados = new TreeMap<>();
        cambios.forEach((campo, valor) -> {
            if (!Objects.equals(anteriores.get(campo), valor)) {
                modificados.put(campo, valor);
            }
        });
        if (!modificados.isEmpty()) {
            recuperarCambiosRechazados(usuario, nuevos, modificados);
            guardar(usuario, datos, anteriores, nuevos, modificados);
        }
        return nivel == null ? perfiles.obtener(usuarioId) : perfiles.cambiarNivel(usuarioId, nivel);
    }

    /** Un PATCH rechazado no aplicó ninguno de sus campos: la corrección reenvía también los restantes. */
    private void recuperarCambiosRechazados(Usuario usuario, Map<String, String> nuevos,
            Map<String, String> modificados) {
        if (usuario.getSincronizacionBrokerEstado() == EstadoSincronizacionBroker.RECHAZADO) {
            historial.findByUsuarioIdAndVersionDatos(usuario.getId(), usuario.getVersionDatos()).ifPresent(rechazo ->
                rechazo.getNuevos().keySet().forEach(campo -> modificados.putIfAbsent(campo, nuevos.get(campo))));
        }
    }

    private void guardar(Usuario usuario, DatosBroker datos, Map<String, String> anteriores,
            Map<String, String> nuevos, Map<String, String> modificados) {
        if (usuario.getSincronizacionBrokerEstado() == EstadoSincronizacionBroker.PENDIENTE) {
            throw new ReglaAdministracionException("Hay una edición de identificación pendiente de respuesta");
        }
        Instant ahora = reloj.instant();
        Identificacion identificacion = identificacion(nuevos);
        if (identificacion.fechaNacimiento().plusYears(propiedades.edadMinima())
                .isAfter(LocalDate.ofInstant(ahora, ZoneOffset.UTC))) {
            throw new DatosRegistroInvalidosException(Map.of(
                "identificacion.fechaNacimiento", "no cumple la edad mínima"));
        }
        DocumentoProtegido documento = prepararDocumento(usuario.getId(), identificacion, modificados);
        String origen = usuario.getSincronizacionBrokerEstado() == EstadoSincronizacionBroker.RECHAZADO
            ? "CORRECCION_RECHAZO" : "EDICION_PERFIL";
        usuario.corregirNombre(nuevos.get("nombre"), nuevos.get("apellido"), ahora);
        datos.corregir(identificacion, documento, new Direccion(nuevos.get("direccion.linea"),
            nuevos.get("direccion.ciudad"), nuevos.get("direccion.departamento"),
            nuevos.get("direccion.codigoPostal"), nuevos.get("direccion.pais")));
        usuario.iniciarSincronizacionBroker(ahora);
        usuarios.save(usuario);
        datosBroker.save(datos);
        Map<String, String> previos = new TreeMap<>();
        modificados.keySet().forEach(campo -> previos.put(campo, anteriores.get(campo)));
        protegerDocumento(previos);
        protegerDocumento(modificados);
        historial.save(new HistorialIdentificacion(usuario.getId(), usuario.getVersionDatos(), origen,
            ahora, previos, modificados));
        outbox.save(eventos.nuevo(DATOS_IDENTIFICACION_ACTUALIZADOS, "Usuario", usuario.getId(), Map.of(
            "usuarioId", usuario.getId().toString(), "versionDatos", usuario.getVersionDatos(),
            "origen", origen, "campos", modificados.keySet().stream().sorted().toList()), ahora));
    }

    private DocumentoProtegido prepararDocumento(UUID usuarioId, Identificacion identificacion,
            Map<String, String> modificados) {
        if (!modificados.containsKey(DOCUMENTO) && !modificados.containsKey("identificacion.tipoDocumento")) {
            return null;
        }
        String huella = cifrado.huella(identificacion.tipoDocumento(), identificacion.numeroDocumento());
        if (datosBroker.existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(
                identificacion.tipoDocumento(), huella, usuarioId)) {
            throw new DocumentoYaRegistradoException();
        }
        return new DocumentoProtegido(cifrado.cifrar(identificacion.numeroDocumento()), huella);
    }

    private void protegerDocumento(Map<String, String> valores) {
        if (valores.containsKey(DOCUMENTO)) {
            valores.put(DOCUMENTO, cifrado.cifrar(valores.get(DOCUMENTO)));
        }
    }

    private Map<String, String> valores(Usuario usuario, DatosBroker datos) {
        Identificacion identidad = datos.identificacion(cifrado.descifrar(datos.getNumeroDocumentoCifrado()));
        Direccion direccion = datos.direccion();
        Map<String, String> valores = new TreeMap<>();
        valores.put("nombre", usuario.getNombre());
        valores.put("apellido", usuario.getApellido());
        valores.put("identificacion.tipoDocumento", identidad.tipoDocumento().name());
        valores.put(DOCUMENTO, identidad.numeroDocumento());
        valores.put("identificacion.fechaNacimiento", identidad.fechaNacimiento().toString());
        valores.put("identificacion.paisCiudadania", identidad.paisCiudadania());
        valores.put("identificacion.paisNacimiento", identidad.paisNacimiento());
        valores.put("identificacion.paisResidenciaFiscal", identidad.paisResidenciaFiscal());
        valores.put("direccion.linea", direccion.linea());
        valores.put("direccion.ciudad", direccion.ciudad());
        valores.put("direccion.departamento", direccion.departamento());
        valores.put("direccion.codigoPostal", direccion.codigoPostal());
        valores.put("direccion.pais", direccion.pais());
        return valores;
    }

    private static Identificacion identificacion(Map<String, String> valores) {
        return new Identificacion(TipoDocumento.valueOf(valores.get("identificacion.tipoDocumento")),
            valores.get(DOCUMENTO), LocalDate.parse(valores.get("identificacion.fechaNacimiento")),
            valores.get("identificacion.paisCiudadania"), valores.get("identificacion.paisNacimiento"),
            valores.get("identificacion.paisResidenciaFiscal"));
    }

    /** Solo los valores enviados en esa versión, aunque después se haya editado de nuevo el perfil. */
    @Transactional(readOnly = true)
    public VersionIdentificacion obtenerVersion(UUID usuarioId, int versionDatos) {
        HistorialIdentificacion version = historial.findByUsuarioIdAndVersionDatos(usuarioId, versionDatos)
            .orElseThrow(UsuarioNoEncontradoException::new);
        Map<String, String> campos = new TreeMap<>(version.getNuevos());
        if (campos.containsKey(DOCUMENTO)) {
            campos.put(DOCUMENTO, cifrado.descifrar(campos.get(DOCUMENTO)));
        }
        return new VersionIdentificacion(usuarioId, versionDatos, Map.copyOf(campos));
    }

    public record VersionIdentificacion(UUID usuarioId, int versionDatos, Map<String, String> campos) {

        @Override
        public String toString() {
            return "VersionIdentificacion[usuarioId=" + usuarioId + ", versionDatos=" + versionDatos + "]";
        }
    }
}
