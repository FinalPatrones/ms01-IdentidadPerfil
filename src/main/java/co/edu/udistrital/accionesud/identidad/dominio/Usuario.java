package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/** Usuario de la plataforma con sus credenciales y roles (bd_identidad). */
@Entity
@Table(name = "usuario")
public class Usuario extends AbstractAggregateRoot<Usuario> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String correo;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String apellido;

    @Column(nullable = false)
    private String telefono;

    @Column(name = "hash_contrasena", nullable = false)
    private String hashContrasena;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoUsuario estado;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuario_rol", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "rol_codigo")
    @Enumerated(EnumType.STRING)
    private Set<Rol> roles = EnumSet.noneOf(Rol.class);

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Column(name = "estado_cambiado_en", nullable = false)
    private Instant estadoCambiadoEn;

    /** Claim {@code sv} del access token; al subir, los tokens anteriores dejan de valer. */
    @Column(name = "version_sesion", nullable = false)
    private int versionSesion;

    /** Falso: rigen las preferencias de notificación predeterminadas. */
    @Column(name = "notificaciones_personalizadas", nullable = false)
    private boolean notificacionesPersonalizadas;

    /** Usuario de prueba: el administrador le apagó el código del login y de las operaciones sensibles. */
    @Column(name = "mfa_exento", nullable = false)
    private boolean mfaExento;

    @Column(name = "version_datos", nullable = false)
    private int versionDatos;

    @Enumerated(EnumType.STRING)
    @Column(name = "sincronizacion_broker_estado")
    private EstadoSincronizacionBroker sincronizacionBrokerEstado;

    @Column(name = "sincronizacion_broker_motivo")
    private String sincronizacionBrokerMotivo;

    @Column(name = "sincronizacion_broker_fecha")
    private Instant sincronizacionBrokerFecha;

    /** Requerido por JPA. */
    protected Usuario() {
    }

    /** Crea un inversionista pendiente de verificar su contacto; el correo se guarda en minúsculas. */
    public static Usuario nuevoInversionista(
            String correo, String nombre, String apellido, String telefono, String hashContrasena, Instant ahora) {
        Usuario usuario = new Usuario();
        usuario.id = UUID.randomUUID();
        usuario.correo = normalizarCorreo(correo);
        usuario.nombre = nombre.trim();
        usuario.apellido = apellido.trim();
        usuario.telefono = telefono;
        usuario.hashContrasena = hashContrasena;
        usuario.estado = EstadoUsuario.PENDIENTE_VERIFICACION;
        usuario.roles = EnumSet.of(Rol.INVERSIONISTA);
        usuario.creadoEn = ahora;
        usuario.actualizadoEn = ahora;
        usuario.estadoCambiadoEn = ahora;
        // Al guardarlo, Spring Data publica el evento y se crea su avatar (AUD-232).
        usuario.registerEvent(new UsuarioCreado(usuario.id));
        return usuario;
    }

    /**
     * Usuario interno creado por un administrador (S3-09 · HU-09). Nace ACTIVO con una
     * contraseña que nadie conoce: la define con la recuperación de contraseña.
     */
    public static Usuario nuevoInterno(
            String correo, String nombre, String apellido, String telefono, Set<Rol> roles,
            String hashContrasena, Instant ahora) {
        Usuario usuario = nuevoInversionista(correo, nombre, apellido, telefono, hashContrasena, ahora);
        usuario.estado = EstadoUsuario.ACTIVO;
        usuario.roles = EnumSet.copyOf(roles);
        return usuario;
    }

    /** Pasa a ACTIVO al validar el código de verificación. */
    public void activar(Instant ahora) {
        if (estado != EstadoUsuario.PENDIENTE_VERIFICACION) {
            throw new IllegalStateException("Solo se activa una cuenta pendiente de verificación");
        }
        estado = EstadoUsuario.ACTIVO;
        actualizadoEn = ahora;
        estadoCambiadoEn = ahora;
    }

    /**
     * Cambia el estado (administración o eventos de ms09). Una cuenta pendiente de
     * verificación solo se activa con su código.
     *
     * @return el estado anterior
     */
    public EstadoUsuario cambiarEstado(EstadoUsuario nuevo, Instant ahora) {
        if (estado == EstadoUsuario.PENDIENTE_VERIFICACION || nuevo == EstadoUsuario.PENDIENTE_VERIFICACION) {
            throw new IllegalStateException("Una cuenta pendiente de verificación no cambia de estado así");
        }
        EstadoUsuario anterior = estado;
        estado = nuevo;
        actualizadoEn = ahora;
        estadoCambiadoEn = ahora;
        return anterior;
    }

    /** Reemplaza los roles (HU-09 CA1); deben quedar uno o más. */
    public void asignarRoles(Set<Rol> nuevos, Instant ahora) {
        if (nuevos.isEmpty()) {
            throw new IllegalArgumentException("El usuario debe tener al menos un rol");
        }
        roles = EnumSet.copyOf(nuevos);
        actualizadoEn = ahora;
    }

    /** Corrección del nombre que rechazó el bróker (HU-08 CA3). */
    public void corregirNombre(String nuevoNombre, String nuevoApellido, Instant ahora) {
        nombre = nuevoNombre.trim();
        apellido = nuevoApellido.trim();
        actualizadoEn = ahora;
    }

    public void cambiarContrasena(String nuevoHash, Instant ahora) {
        hashContrasena = nuevoHash;
        actualizadoEn = ahora;
    }

    /** S6-36: el cambio local todavía no está confirmado por el bróker. */
    @SuppressWarnings("PMD.NullAssignment") // NULL es la ausencia de rechazo definida en el contrato y la BD.
    public void iniciarSincronizacionBroker(Instant ahora) {
        versionDatos = Math.incrementExact(versionDatos);
        sincronizacionBrokerEstado = EstadoSincronizacionBroker.PENDIENTE;
        sincronizacionBrokerMotivo = null;
        sincronizacionBrokerFecha = ahora;
    }

    /** Solo la primera respuesta a la versión pendiente puede completar el cambio. */
    public boolean resolverSincronizacionBroker(int version, String motivo, Instant ahora) {
        if (version != versionDatos || sincronizacionBrokerEstado != EstadoSincronizacionBroker.PENDIENTE) {
            return false;
        }
        sincronizacionBrokerEstado = motivo == null
            ? EstadoSincronizacionBroker.SINCRONIZADO : EstadoSincronizacionBroker.RECHAZADO;
        sincronizacionBrokerMotivo = motivo;
        sincronizacionBrokerFecha = ahora;
        return true;
    }

    public int getVersionDatos() {
        return versionDatos;
    }

    public EstadoSincronizacionBroker getSincronizacionBrokerEstado() {
        return sincronizacionBrokerEstado;
    }

    public String getSincronizacionBrokerMotivo() {
        return sincronizacionBrokerMotivo;
    }

    public Instant getSincronizacionBrokerFecha() {
        return sincronizacionBrokerFecha;
    }

    /** Invalida los access tokens emitidos hasta ahora (los que llevan una versión menor). */
    public int revocarSesiones() {
        versionSesion++;
        return versionSesion;
    }

    public void marcarNotificacionesPersonalizadas(Instant ahora) {
        notificacionesPersonalizadas = true;
        actualizadoEn = ahora;
    }

    /** Apaga (true) o vuelve a exigir (false) el código del login y de las operaciones sensibles. */
    public void eximirMfa(boolean exento, Instant ahora) {
        mfaExento = exento;
        actualizadoEn = ahora;
    }

    public boolean tieneRol(Rol rol) {
        return roles.contains(rol);
    }

    public boolean pendienteDeVerificacion() {
        return estado == EstadoUsuario.PENDIENTE_VERIFICACION;
    }

    public static String normalizarCorreo(String correo) {
        return correo.trim().toLowerCase(Locale.ROOT);
    }

    public UUID getId() {
        return id;
    }

    public String getCorreo() {
        return correo;
    }

    public String getNombre() {
        return nombre;
    }

    public String getApellido() {
        return apellido;
    }

    public String getTelefono() {
        return telefono;
    }

    public String getHashContrasena() {
        return hashContrasena;
    }

    public EstadoUsuario getEstado() {
        return estado;
    }

    public Set<Rol> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public Instant getEstadoCambiadoEn() {
        return estadoCambiadoEn;
    }

    public int getVersionSesion() {
        return versionSesion;
    }

    public boolean isNotificacionesPersonalizadas() {
        return notificacionesPersonalizadas;
    }

    public boolean isMfaExento() {
        return mfaExento;
    }
}
