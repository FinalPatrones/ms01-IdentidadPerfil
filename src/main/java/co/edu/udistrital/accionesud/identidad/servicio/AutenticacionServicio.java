package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Duration;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Inicio de sesión en dos pasos (S3-07 y S3-08 · RF-03 · CU-01): contraseña y
 * luego código MFA enviado por ms08. Solo el segundo paso entrega el token.
 */
@Service
public class AutenticacionServicio {

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder codificador;
    private final CodigosMfa codigos;
    private final AlmacenMfa almacen;
    private final EnvioMfa envio;
    private final EmisorTokens emisor;
    private final Duration vigenciaMfa;
    private final int intentosMaximos;
    private final String canalMfa;
    private final boolean mfaPorCorreo;
    /** Hash de relleno para que un correo inexistente tarde lo mismo que uno real. */
    private final String hashRelleno;

    public AutenticacionServicio(
            UsuarioRepositorio usuarios, PasswordEncoder codificador, CodigosMfa codigos, AlmacenMfa almacen,
            EnvioMfa envio, EmisorTokens emisor, PropiedadesMs01 propiedades) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.codigos = codigos;
        this.almacen = almacen;
        this.envio = envio;
        this.emisor = emisor;
        this.vigenciaMfa = propiedades.mfa().vigencia();
        this.intentosMaximos = propiedades.mfa().intentosMaximos();
        this.canalMfa = propiedades.mfa().canal();
        this.mfaPorCorreo = propiedades.mfa().porCorreo();
        this.hashRelleno = codificador.encode("relleno-para-tiempo-constante");
    }

    /** Paso 1: valida la contraseña y envía un código nuevo, que reemplaza al anterior. */
    public DesafioMfa iniciarSesion(String correo, String contrasena) {
        Optional<Usuario> encontrado = usuarios.findByCorreo(Usuario.normalizarCorreo(correo));
        String hash = encontrado.map(Usuario::getHashContrasena).orElse(hashRelleno);
        boolean valida = codificador.matches(contrasena, hash);
        if (encontrado.isEmpty() || !valida) {
            throw new CredencialesInvalidasException();
        }
        Usuario usuario = encontrado.get();
        if (usuario.pendienteDeVerificacion()) {
            throw new CuentaSinVerificarException();
        }

        String codigo = codigos.generar();
        almacen.guardar(usuario.getId(), codigos.hash(usuario.getId(), codigo), vigenciaMfa);
        try {
            envio.enviarCodigo(destino(usuario, mfaPorCorreo), codigo);
        } catch (EnvioMfaException e) {
            almacen.eliminar(usuario.getId());
            throw e;
        }
        return new DesafioMfa(canalMfa, enmascararDestino(usuario, mfaPorCorreo), vigenciaMfa.toSeconds());
    }

    /**
     * Paso 2: valida el código y emite el access token. El código es de un solo uso.
     * Una cuenta sin verificar nunca recibe token, aunque tenga el código de verificación.
     */
    public TokenAcceso verificarMfa(String correo, String codigo) {
        Usuario usuario = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(u -> !u.pendienteDeVerificacion())
            .orElseThrow(CodigoMfaVencidoException::new);
        String hashGuardado = almacen.obtener(usuario.getId())
            .orElseThrow(CodigoMfaVencidoException::new);

        if (!codigos.coincide(usuario.getId(), codigo, hashGuardado)) {
            long intentos = almacen.registrarIntentoFallido(usuario.getId());
            int restantes = (int) Math.max(0, intentosMaximos - intentos);
            if (restantes == 0) {
                almacen.eliminar(usuario.getId());
                throw new IntentosMfaAgotadosException();
            }
            throw new CodigoMfaInvalidoException(restantes);
        }
        almacen.eliminar(usuario.getId());
        return emisor.emitir(usuario);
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
}
