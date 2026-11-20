package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.CertificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administración de usuarios internos, roles y estado (S3-09 · HU-09 · RF-40 ·
 * CU-26). Reglas: el rol INVERSIONISTA nace con el registro, se puede quitar y solo se
 * devuelve a quien tiene perfil de inversionista; queda al menos un rol; COMISIONISTA exige
 * certificación; nunca queda la plataforma sin un administrador habilitado y nadie
 * se desactiva ni se quita el rol de administrador a sí mismo. Cada cambio queda en
 * el log de auditoría ({@code auditoria}) y revoca los access tokens del afectado.
 */
@Service
public class AdministracionServicio {

    /** Roles que un administrador puede asignar. */
    public static final Set<Rol> ROLES_INTERNOS = EnumSet.of(
        Rol.COMISIONISTA, Rol.ADMINISTRADOR, Rol.OFICIAL_CUMPLIMIENTO, Rol.JUNTA_DIRECTIVA);

    private static final Logger AUDITORIA = LoggerFactory.getLogger("auditoria");
    private static final Set<EstadoUsuario> HABILITADOS =
        EnumSet.of(EstadoUsuario.ACTIVO, EstadoUsuario.OPERACIONES_RESTRINGIDAS);
    private static final int BYTES_CONTRASENA = 32;
    private static final String CAMPO_ROLES = "roles";

    private final SecureRandom aleatorio = new SecureRandom();
    private final UsuarioRepositorio usuarios;
    private final CertificacionRepositorio certificaciones;
    private final PerfilRepositorio perfiles;
    private final EstadoServicio estados;
    private final SesionServicio sesiones;
    private final PasswordEncoder codificador;
    private final Clock reloj;

    public AdministracionServicio(
            UsuarioRepositorio usuarios, CertificacionRepositorio certificaciones, PerfilRepositorio perfiles,
            EstadoServicio estados, SesionServicio sesiones, PasswordEncoder codificador, Clock reloj) {
        this.usuarios = usuarios;
        this.certificaciones = certificaciones;
        this.perfiles = perfiles;
        this.estados = estados;
        this.sesiones = sesiones;
        this.codificador = codificador;
        this.reloj = reloj;
    }

    /** Listado con filtros opcionales, del más reciente al más antiguo. */
    @Transactional(readOnly = true)
    public Page<Usuario> listar(Rol rol, EstadoUsuario estado, String texto, int pagina, int tamano) {
        return usuarios.findAll(filtro(rol, estado, texto),
            PageRequest.of(pagina, tamano, Sort.by(Sort.Direction.DESC, "creadoEn")));
    }

    @Transactional(readOnly = true)
    public DetalleUsuario detalle(UUID id) {
        return detalle(buscar(id));
    }

    /**
     * Crea un usuario interno ACTIVO (HU-09 CA1). Su contraseña es aleatoria y nadie
     * la conoce: la define con {@code POST /auth/contrasena/recuperar}.
     */
    @Transactional
    public DetalleUsuario crear(SolicitudInterno solicitud, UUID actorId) {
        validarRolesInternos(solicitud.roles());
        exigirCertificacion(solicitud.roles(), null, solicitud.certificacion());
        if (usuarios.existsByCorreo(Usuario.normalizarCorreo(solicitud.correo()))) {
            throw new CorreoYaRegistradoException();
        }
        Instant ahora = reloj.instant();
        Usuario usuario = Usuario.nuevoInterno(
            solicitud.correo(), solicitud.nombre(), solicitud.apellido(), solicitud.telefono(), solicitud.roles(),
            codificador.encode(contrasenaAleatoria()), ahora);
        try {
            usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException e) {
            throw new CorreoYaRegistradoException(e);
        }
        if (solicitud.certificacion() != null) {
            guardarCertificacion(usuario.getId(), solicitud.certificacion(), actorId, ahora);
        }
        AUDITORIA.info("accion=crear-usuario actor={} usuario={} roles={}",
            actorId, usuario.getId(), solicitud.roles());
        return detalle(usuario);
    }

    /** Reemplaza los roles (HU-09 CA1); el cambio se refleja en el siguiente token. */
    @Transactional
    public DetalleUsuario cambiarRoles(
            UUID id, Set<Rol> roles, CertificacionComisionista.Datos certificacion, UUID actorId) {
        Usuario usuario = buscarGestionable(id);
        Set<Rol> anteriores = EnumSet.noneOf(Rol.class);
        anteriores.addAll(usuario.getRoles());
        validarCambioDeRoles(usuario, anteriores, roles, actorId);
        exigirCertificacion(roles, usuario.getId(), certificacion);
        Instant ahora = reloj.instant();
        if (certificacion != null) {
            guardarCertificacion(usuario.getId(), certificacion, actorId, ahora);
        }
        if (!anteriores.equals(roles)) {
            usuario.asignarRoles(roles, ahora);
            usuarios.save(usuario);
            sesiones.invalidarAccesos(usuario);
            AUDITORIA.info("accion=cambiar-roles actor={} usuario={} antes={} despues={}",
                actorId, usuario.getId(), anteriores, roles);
        }
        return detalle(usuario);
    }

    /** Activa, desactiva o restringe (HU-09 CA1 y CA3). */
    @Transactional
    public DetalleUsuario cambiarEstado(UUID id, EstadoUsuario nuevo, String motivo, UUID actorId) {
        if (nuevo == EstadoUsuario.PENDIENTE_VERIFICACION) {
            throw new DatosRegistroInvalidosException(Map.of(
                "estado", "debe ser ACTIVO, INACTIVO u OPERACIONES_RESTRINGIDAS"));
        }
        Usuario usuario = buscarGestionable(id);
        if (nuevo == EstadoUsuario.INACTIVO) {
            validarDesactivacion(usuario, actorId);
        }
        EstadoUsuario anterior = usuario.getEstado();
        if (estados.cambiar(usuario, nuevo, motivo.trim(), actorId)) {
            AUDITORIA.info("accion=cambiar-estado actor={} usuario={} antes={} despues={}",
                actorId, usuario.getId(), anterior, nuevo);
        }
        return detalle(usuario);
    }

    /**
     * Quedan uno o más roles; INVERSIONISTA se puede quitar (el usuario no tiene que ser
     * inversionista) y solo se vuelve a asignar a quien se registró como inversionista, porque
     * exige el perfil bursátil y la cuenta en el custodio que nacen con el registro. Nadie deja
     * la plataforma sin administradores ni se quita a sí mismo el rol.
     */
    private void validarCambioDeRoles(Usuario usuario, Set<Rol> anteriores, Set<Rol> roles, UUID actorId) {
        if (roles.isEmpty()) {
            throw new DatosRegistroInvalidosException(Map.of(CAMPO_ROLES, "debe tener al menos un rol"));
        }
        if (!anteriores.contains(Rol.INVERSIONISTA) && roles.contains(Rol.INVERSIONISTA)
                && !perfiles.existsById(usuario.getId())) {
            throw new DatosRegistroInvalidosException(Map.of(CAMPO_ROLES,
                "INVERSIONISTA solo se asigna a quien se registró como inversionista "
                    + "(perfil y cuenta en el custodio)"));
        }
        Set<Rol> internos = EnumSet.noneOf(Rol.class);
        internos.addAll(roles);
        internos.remove(Rol.INVERSIONISTA);
        validarRolesInternos(internos, true);
        if (anteriores.contains(Rol.ADMINISTRADOR) && !roles.contains(Rol.ADMINISTRADOR)) {
            validarPerdidaDeAdministrador(usuario, actorId);
        }
    }

    private void validarPerdidaDeAdministrador(Usuario usuario, UUID actorId) {
        if (usuario.getId().equals(actorId)) {
            throw new ReglaAdministracionException("No puede quitarse su propio rol de administrador");
        }
        if (esUltimoAdministrador(usuario)) {
            throw new ReglaAdministracionException(
                "Es el último administrador habilitado: no se le puede quitar el rol");
        }
    }

    private void validarDesactivacion(Usuario usuario, UUID actorId) {
        if (usuario.getId().equals(actorId)) {
            throw new ReglaAdministracionException("No puede desactivar su propia cuenta");
        }
        if (usuario.tieneRol(Rol.ADMINISTRADOR) && esUltimoAdministrador(usuario)) {
            throw new ReglaAdministracionException("Es el último administrador habilitado: no se puede desactivar");
        }
    }

    private boolean esUltimoAdministrador(Usuario usuario) {
        return HABILITADOS.contains(usuario.getEstado()) && quedaSinAdministradores();
    }

    /** ¿Quitarle el rol o desactivar a este administrador dejaría cero habilitados? */
    private boolean quedaSinAdministradores() {
        return usuarios.contarConRol(Rol.ADMINISTRADOR, HABILITADOS) <= 1;
    }

    private static void validarRolesInternos(Set<Rol> roles) {
        validarRolesInternos(roles, false);
    }

    private static void validarRolesInternos(Set<Rol> roles, boolean permitirVacio) {
        if (roles.isEmpty() && !permitirVacio) {
            throw new DatosRegistroInvalidosException(Map.of(CAMPO_ROLES, "debe tener al menos un rol"));
        }
        if (!ROLES_INTERNOS.containsAll(roles)) {
            throw new DatosRegistroInvalidosException(Map.of(
                CAMPO_ROLES, "solo se asignan COMISIONISTA, ADMINISTRADOR, OFICIAL_CUMPLIMIENTO o JUNTA_DIRECTIVA"));
        }
    }

    /** HU-09 CA3: el comisionista necesita certificación (la nueva o una ya registrada). */
    private void exigirCertificacion(Set<Rol> roles, UUID usuarioId, CertificacionComisionista.Datos nueva) {
        if (roles.contains(Rol.COMISIONISTA) && nueva == null
                && (usuarioId == null || !certificaciones.existsById(usuarioId))) {
            throw new DatosRegistroInvalidosException(Map.of(
                "certificacion", "es obligatoria para el rol COMISIONISTA"));
        }
    }

    private void guardarCertificacion(
            UUID usuarioId, CertificacionComisionista.Datos datos, UUID actorId, Instant ahora) {
        CertificacionComisionista certificacion = certificaciones.findById(usuarioId)
            .orElseGet(() -> new CertificacionComisionista(usuarioId));
        certificacion.registrar(datos, actorId, ahora);
        certificaciones.save(certificacion);
    }

    private Usuario buscar(UUID id) {
        return usuarios.findById(id).orElseThrow(UsuarioNoEncontradoException::new);
    }

    /** Una cuenta pendiente de verificación aún no existe para la administración. */
    private Usuario buscarGestionable(UUID id) {
        Usuario usuario = buscar(id);
        if (usuario.pendienteDeVerificacion()) {
            throw new ReglaAdministracionException("La cuenta aún no verificó su contacto");
        }
        return usuario;
    }

    private DetalleUsuario detalle(Usuario usuario) {
        return new DetalleUsuario(usuario, certificaciones.findById(usuario.getId())
            .map(CertificacionComisionista::datos).orElse(null));
    }

    private String contrasenaAleatoria() {
        byte[] bytes = new byte[BYTES_CONTRASENA];
        aleatorio.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    static Specification<Usuario> filtro(Rol rol, EstadoUsuario estado, String texto) {
        return (raiz, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (rol != null) {
                Join<Usuario, Rol> roles = raiz.join(CAMPO_ROLES);
                condiciones.add(cb.equal(roles, rol));
                consulta.distinct(true);
            }
            if (estado != null) {
                condiciones.add(cb.equal(raiz.get("estado"), estado));
            }
            if (texto != null && !texto.isBlank()) {
                String patron = "%" + texto.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                Expression<String> nombre = cb.lower(cb.concat(cb.concat(raiz.get("nombre"), " "),
                    raiz.get("apellido")));
                condiciones.add(cb.or(
                    cb.like(cb.lower(raiz.get("correo")), patron, '\\'), cb.like(nombre, patron, '\\')));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
    }

    /** Datos de un usuario interno nuevo; la certificación solo para comisionistas. */
    public record SolicitudInterno(
            String nombre, String apellido, String correo, String telefono, Set<Rol> roles,
            CertificacionComisionista.Datos certificacion) {
    }

    /** Usuario con su certificación de comisionista, si la tiene. */
    public record DetalleUsuario(Usuario usuario, CertificacionComisionista.Datos certificacion) {
    }
}
