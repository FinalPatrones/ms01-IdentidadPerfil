package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación del contacto antes de activar la cuenta (HU-06 CA2): el correo con
 * {@code MS01_MFA_CANAL=correo}, el teléfono con {@code sms} o {@code whatsapp}. Reutiliza el
 * mecanismo del MFA: código de 6 dígitos con HMAC en db05 ({@code mfa:{userId}}) y
 * envío síncrono por ms08. Mientras la cuenta está pendiente no se puede iniciar
 * sesión, así que el código guardado solo puede ser el de verificación.
 * Al validarlo la cuenta pasa a ACTIVO y {@code UsuarioRegistrado} entra al outbox.
 */
@Service
public class VerificacionContactoServicio {

    public static final String EVENTO_USUARIO_REGISTRADO = "UsuarioRegistrado";

    private static final Logger LOG = LoggerFactory.getLogger(VerificacionContactoServicio.class);
    private static final String VENCIDO = "El código venció o no existe; solicite uno nuevo";

    private final UsuarioRepositorio usuarios;
    private final OutboxRepositorio outbox;
    private final FabricaEventos eventos;
    private final CodigosMfa codigos;
    private final AlmacenMfa almacen;
    private final EnvioMfa envio;
    private final Clock reloj;
    private final Duration vigencia;
    private final int intentosMaximos;
    private final String canal;
    private final boolean porCorreo;
    private final int enviosMaximos;
    private final Duration ventanaEnvios;

    public VerificacionContactoServicio(
            UsuarioRepositorio usuarios, OutboxRepositorio outbox, FabricaEventos eventos, CodigosMfa codigos,
            AlmacenMfa almacen, EnvioMfa envio, Clock reloj, PropiedadesMs01 ms01, PropiedadesRegistro registro) {
        this.usuarios = usuarios;
        this.outbox = outbox;
        this.eventos = eventos;
        this.codigos = codigos;
        this.almacen = almacen;
        this.envio = envio;
        this.reloj = reloj;
        this.vigencia = ms01.mfa().vigencia();
        this.intentosMaximos = ms01.mfa().intentosMaximos();
        this.canal = ms01.mfa().canal();
        this.porCorreo = ms01.mfa().porCorreo();
        this.enviosMaximos = registro.enviosMaximos();
        this.ventanaEnvios = registro.ventanaEnvios();
    }

    /**
     * Primer envío, justo después del registro. Si ms08 falla la cuenta ya existe:
     * se informa {@code enviado=false} y el usuario pide un reenvío.
     */
    public Verificacion iniciar(Usuario usuario) {
        try {
            return enviar(usuario);
        } catch (EnvioMfaException e) {
            LOG.warn("No se pudo enviar el código de verificación del usuario {}", usuario.getId());
            return new Verificacion(canal, AutenticacionServicio.enmascararDestino(usuario, porCorreo),
                vigencia.toSeconds(), false);
        }
    }

    /**
     * Reenvío pedido por el usuario. Si el correo no existe o la cuenta ya está
     * activa no hace nada, para no revelar qué correos hay registrados.
     */
    public Optional<Verificacion> reenviar(String correo) {
        return usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(Usuario::pendienteDeVerificacion)
            .map(this::enviar);
    }

    /** Valida el código, activa la cuenta y deja {@code UsuarioRegistrado} en el outbox (misma transacción). */
    @Transactional
    public Usuario verificar(String correo, String codigo) {
        Usuario usuario = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(Usuario::pendienteDeVerificacion)
            .orElseThrow(() -> new CodigoMfaVencidoException(VENCIDO));
        String hashGuardado = almacen.obtener(usuario.getId())
            .orElseThrow(() -> new CodigoMfaVencidoException(VENCIDO));

        if (!codigos.coincide(usuario.getId(), codigo, hashGuardado)) {
            long intentos = almacen.registrarIntentoFallido(usuario.getId());
            int restantes = (int) Math.max(0, intentosMaximos - intentos);
            if (restantes == 0) {
                almacen.eliminar(usuario.getId());
                throw new IntentosMfaAgotadosException("Se agotaron los intentos; solicite un código nuevo");
            }
            throw new CodigoMfaInvalidoException(restantes);
        }
        almacen.eliminar(usuario.getId());
        activar(usuario);
        return usuario;
    }

    /**
     * Activa sin código una cuenta pendiente (usuario de prueba al que el administrador le
     * apagó la verificación en dos pasos): mismo resultado que {@link #verificar}, y el
     * código que tuviera pendiente deja de servir.
     */
    @Transactional
    public void activarSinCodigo(Usuario usuario) {
        if (!usuario.pendienteDeVerificacion()) {
            return;
        }
        almacen.eliminar(usuario.getId());
        activar(usuario);
    }

    private void activar(Usuario usuario) {
        Instant ahora = reloj.instant();
        usuario.activar(ahora);
        usuarios.save(usuario);
        outbox.save(eventos.nuevo(EVENTO_USUARIO_REGISTRADO, "Usuario", usuario.getId(), datosEvento(usuario), ahora));
    }

    private Verificacion enviar(Usuario usuario) {
        if (almacen.registrarEnvio(usuario.getId(), ventanaEnvios) > enviosMaximos) {
            throw new EnviosAgotadosException();
        }
        String codigo = codigos.generar();
        almacen.guardar(usuario.getId(), codigos.hash(usuario.getId(), codigo), vigencia);
        try {
            envio.enviarCodigo(AutenticacionServicio.destino(usuario, porCorreo), codigo);
        } catch (EnvioMfaException e) {
            almacen.eliminar(usuario.getId());
            throw e;
        }
        return new Verificacion(canal, AutenticacionServicio.enmascararDestino(usuario, porCorreo),
            vigencia.toSeconds(), true);
    }

    /** Contrato E01: sin contraseña, documento, fecha de nacimiento ni dirección. */
    private static Map<String, Object> datosEvento(Usuario usuario) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("usuarioId", usuario.getId().toString());
        datos.put("correo", usuario.getCorreo());
        datos.put("nombre", usuario.getNombre());
        datos.put("apellido", usuario.getApellido());
        datos.put("telefono", usuario.getTelefono());
        datos.put("roles", usuario.getRoles().stream().map(Rol::name).sorted().toList());
        return datos;
    }

    /** A dónde se envió el código, cuánto dura y si ms08 lo aceptó. */
    public record Verificacion(String canal, String destino, long expiraEn, boolean enviado) {
    }
}
