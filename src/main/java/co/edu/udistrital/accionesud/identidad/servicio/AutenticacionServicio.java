package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.LimitesAcceso;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio.SesionEmitida;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Inicio de sesión en dos pasos (S3-07 y S3-08 · RF-03 · CU-01 · HU-07 · HU-10):
 * contraseña y luego código MFA enviado por ms08. Solo el segundo paso entrega
 * los tokens. Los fallos de contraseña y los códigos agotados bloquean el login
 * por un rato ({@link LimitesAcceso}). Un usuario de prueba al que el administrador
 * le apagó la verificación en dos pasos ({@link Usuario#isMfaExento()}) recibe la
 * sesión en el paso 1.
 */
@Service
public class AutenticacionServicio {

    private static final String PROPOSITO_MFA = "mfa";
    private static final Logger AUDITORIA = LoggerFactory.getLogger("auditoria");

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder codificador;
    private final CodigosMfa codigos;
    private final AlmacenMfa almacen;
    private final EnvioMfa envio;
    private final SesionServicio sesiones;
    private final LimitesAcceso limites;
    private final Duration vigenciaMfa;
    private final int intentosMaximos;
    private final String canalMfa;
    private final boolean mfaPorCorreo;
    private final int enviosMaximos;
    private final Duration ventanaEnvios;
    /** Hash de relleno para que un correo inexistente tarde lo mismo que uno real. */
    private final String hashRelleno;

    public AutenticacionServicio(
            UsuarioRepositorio usuarios, PasswordEncoder codificador, CodigosMfa codigos, AlmacenMfa almacen,
            EnvioMfa envio, SesionServicio sesiones, LimitesAcceso limites, PropiedadesMs01 propiedades,
            PropiedadesRegistro registro) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.codigos = codigos;
        this.almacen = almacen;
        this.envio = envio;
        this.sesiones = sesiones;
        this.limites = limites;
        this.vigenciaMfa = propiedades.mfa().vigencia();
        this.intentosMaximos = propiedades.mfa().intentosMaximos();
        this.canalMfa = propiedades.mfa().canal();
        this.mfaPorCorreo = propiedades.mfa().porCorreo();
        this.enviosMaximos = registro.enviosMaximos();
        this.ventanaEnvios = registro.ventanaEnvios();
        this.hashRelleno = codificador.encode("relleno-para-tiempo-constante");
    }

    /**
     * Paso 1: valida la contraseña y envía un código nuevo, que reemplaza al anterior. Si el
     * usuario está exento del código, abre la sesión de una vez.
     *
     * @param ip IP del cliente según inf01; cuenta para el límite de fallos por IP
     */
    public InicioSesion iniciarSesion(String correo, String contrasena, String ip) {
        limites.comprobarLogin(correo, ip);
        Optional<Usuario> encontrado = usuarios.findByCorreo(Usuario.normalizarCorreo(correo));
        String hash = encontrado.map(Usuario::getHashContrasena).orElse(hashRelleno);
        boolean valida = codificador.matches(contrasena, hash);
        if (encontrado.isEmpty() || !valida) {
            limites.registrarFalloLogin(correo, ip);
            throw new CredencialesInvalidasException();
        }
        Usuario usuario = encontrado.get();
        if (usuario.pendienteDeVerificacion()) {
            throw new CuentaSinVerificarException();
        }
        if (usuario.getEstado() == EstadoUsuario.INACTIVO) {
            throw new CuentaInactivaException();
        }
        limites.loginCorrecto(correo);
        if (usuario.isMfaExento()) {
            AUDITORIA.info("accion=login-sin-mfa usuario={}", usuario.getId());
            return InicioSesion.abierta(sesiones.iniciar(usuario));
        }
        enviarCodigo(usuario);
        limites.marcarEnvio(PROPOSITO_MFA, usuario.getId().toString());
        return InicioSesion.conCodigo(desafio(usuario));
    }

    /**
     * Paso 2: valida el código y abre la sesión (access token y refresh token). El
     * código es de un solo uso; al agotar los intentos el login queda bloqueado un rato.
     */
    public SesionEmitida verificarMfa(String correo, String codigo) {
        Usuario usuario = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(u -> u.getEstado().permiteSesion())
            .orElseThrow(CodigoMfaVencidoException::new);
        String hashGuardado = almacen.obtener(usuario.getId())
            .orElseThrow(CodigoMfaVencidoException::new);

        if (!codigos.coincide(usuario.getId(), codigo, hashGuardado)) {
            long intentos = almacen.registrarIntentoFallido(usuario.getId());
            int restantes = (int) Math.max(0, intentosMaximos - intentos);
            if (restantes == 0) {
                almacen.eliminar(usuario.getId());
                limites.bloquear(correo);
                throw new IntentosMfaAgotadosException();
            }
            throw new CodigoMfaInvalidoException(restantes);
        }
        almacen.eliminar(usuario.getId());
        return sesiones.iniciar(usuario);
    }

    /**
     * Reenvía el código de un login en curso (HU-10 CA3): solo si hay un código
     * pendiente, con una espera mínima entre envíos y un máximo por ventana. Si el
     * correo no tiene un login en curso no hace nada, para no revelar si existe.
     */
    public Optional<DesafioMfa> reenviarCodigo(String correo) {
        Optional<Usuario> pendiente = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(u -> u.getEstado().permiteSesion())
            .filter(u -> almacen.obtener(u.getId()).isPresent());
        if (pendiente.isEmpty()) {
            return Optional.empty();
        }
        Usuario usuario = pendiente.get();
        limites.esperarEntreEnvios(PROPOSITO_MFA, usuario.getId().toString());
        if (almacen.registrarEnvio(usuario.getId(), ventanaEnvios) > enviosMaximos) {
            throw new EnviosAgotadosException();
        }
        enviarCodigo(usuario);
        return Optional.of(desafio(usuario));
    }

    private void enviarCodigo(Usuario usuario) {
        String codigo = codigos.generar();
        almacen.guardar(usuario.getId(), codigos.hash(usuario.getId(), codigo), vigenciaMfa);
        try {
            envio.enviarCodigo(destino(usuario, mfaPorCorreo), codigo);
        } catch (EnvioMfaException e) {
            almacen.eliminar(usuario.getId());
            throw e;
        }
    }

    private DesafioMfa desafio(Usuario usuario) {
        return new DesafioMfa(canalMfa, enmascararDestino(usuario, mfaPorCorreo), vigenciaMfa.toSeconds());
    }

    /** A dónde va el código: el correo del usuario o su teléfono, según el canal. */
    static String destino(Usuario usuario, boolean porCorreo) {
        return porCorreo ? usuario.getCorreo() : usuario.getTelefono();
    }

    static String enmascararDestino(Usuario usuario, boolean porCorreo) {
        return porCorreo ? enmascararCorreo(usuario.getCorreo()) : enmascararTelefono(usuario.getTelefono());
    }

    /** ana.perez@ejemplo.com → an***@ejemplo.com. */
    static String enmascararCorreo(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba < 1) {
            return "***";
        }
        return correo.substring(0, Math.min(2, arroba)) + "***" + correo.substring(arroba);
    }

    /** +573001234567 → +57******4567. */
    static String enmascararTelefono(String telefono) {
        if (telefono.length() <= 7) {
            return "***";
        }
        int ocultos = telefono.length() - 7;
        return telefono.substring(0, 3) + "*".repeat(ocultos) + telefono.substring(telefono.length() - 4);
    }

    /** Respuesta de {@code POST /auth/login}: a dónde se envió el código y cuánto dura. */
    public record DesafioMfa(String canal, String destino, long expiraEn) {
    }

    /** Resultado del paso 1: el desafío del código o, si el usuario está exento, la sesión ya abierta. */
    public record InicioSesion(DesafioMfa desafio, SesionEmitida sesion) {

        public static InicioSesion conCodigo(DesafioMfa desafio) {
            return new InicioSesion(desafio, null);
        }

        public static InicioSesion abierta(SesionEmitida sesion) {
            return new InicioSesion(null, sesion);
        }

        public boolean sesionAbierta() {
            return sesion != null;
        }
    }
}
