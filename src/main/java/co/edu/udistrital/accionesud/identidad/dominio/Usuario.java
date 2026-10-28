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

/** Usuario de la plataforma con sus credenciales y roles (bd_identidad). */
@Entity
@Table(name = "usuario")
public class Usuario {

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

    /** Requerido por JPA. */
    protected Usuario() {
    }

    /** Crea un inversionista pendiente de verificar el teléfono; el correo se guarda en minúsculas. */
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
        return usuario;
    }

    /** Pasa a ACTIVO al validar el código de verificación. */
    public void activar(Instant ahora) {
        if (estado != EstadoUsuario.PENDIENTE_VERIFICACION) {
            throw new IllegalStateException("Solo se activa una cuenta pendiente de verificación");
        }
        estado = EstadoUsuario.ACTIVO;
        actualizadoEn = ahora;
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
}
