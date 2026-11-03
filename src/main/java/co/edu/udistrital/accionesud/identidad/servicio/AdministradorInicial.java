package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesAdministracion;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea el primer administrador al arrancar si no hay ninguno y
 * {@code MS01_ADMIN_INICIAL_CORREO} tiene valor (con su teléfono E.164 en
 * {@code MS01_ADMIN_INICIAL_TELEFONO}). Si el correo ya existe, le agrega el rol.
 * Define su contraseña con {@code POST /auth/contrasena/recuperar}.
 */
@Component
public class AdministradorInicial implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdministradorInicial.class);
    private static final String TELEFONO_E164 = "^\\+[1-9]\\d{7,14}$";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder codificador;
    private final PropiedadesAdministracion propiedades;
    private final Clock reloj;

    public AdministradorInicial(
            UsuarioRepositorio usuarios, PasswordEncoder codificador, PropiedadesAdministracion propiedades,
            Clock reloj) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments argumentos) {
        if (!propiedades.configurado()
                || usuarios.contarConRol(Rol.ADMINISTRADOR, EnumSet.allOf(EstadoUsuario.class)) > 0) {
            return;
        }
        Optional<Usuario> existente = usuarios.findByCorreo(Usuario.normalizarCorreo(propiedades.correo()));
        if (existente.isPresent()) {
            Usuario usuario = existente.get();
            if (usuario.pendienteDeVerificacion()) {
                LOG.warn("Administrador inicial: la cuenta {} no ha verificado su contacto", usuario.getId());
                return;
            }
            Set<Rol> roles = EnumSet.of(Rol.ADMINISTRADOR);
            roles.addAll(usuario.getRoles());
            usuario.asignarRoles(roles, reloj.instant());
            usuarios.save(usuario);
            LOG.info("Administrador inicial: rol ADMINISTRADOR agregado al usuario {}", usuario.getId());
            return;
        }
        String telefono = propiedades.telefono();
        if (telefono == null || !telefono.matches(TELEFONO_E164)) {
            LOG.error("Administrador inicial: MS01_ADMIN_INICIAL_TELEFONO falta o no está en E.164; no se crea");
            return;
        }
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        Usuario administrador = Usuario.nuevoInterno(
            propiedades.correo(), valor(propiedades.nombre(), "Administrador"),
            valor(propiedades.apellido(), "Acciones UD"), telefono, EnumSet.of(Rol.ADMINISTRADOR),
            codificador.encode(Base64.getEncoder().encodeToString(bytes)), reloj.instant());
        usuarios.save(administrador);
        LOG.info("Administrador inicial creado ({}); defina la contraseña con la recuperación", administrador.getId());
    }

    private static String valor(String valor, String predeterminado) {
        return valor == null || valor.isBlank() ? predeterminado : valor;
    }
}
