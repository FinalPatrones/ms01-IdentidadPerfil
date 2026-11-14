package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.OperacionSensible;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.mfa.RedisAlmacenMfa;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.sesion.LimitesAcceso;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Código de un solo uso para operaciones sensibles (S4-02c · HU-10 CA4 · HU-33). Lo
 * piden y lo validan otros servicios por la red backend (ms06 para depósitos y retiros),
 * con el mismo mecanismo del MFA del login: 6 dígitos, HMAC con pimienta y TTL en db05,
 * intentos limitados, 60 s entre envíos y envío síncrono por ms08 al canal del MFA.
 *
 * <p>El código queda atado a la operación y a una referencia que pone el servicio que lo
 * pide (p. ej. el monto, {@code USD:150.00}): si el usuario cambia el monto, el código ya
 * no sirve. Al validarse se consume. El código nunca se registra en logs ni en
 * auditoría; solo se anota que se emitió o se usó.
 *
 * <p>Un usuario de prueba exento de la verificación en dos pasos ({@link Usuario#isMfaExento()})
 * no recibe código: {@link #solicitar} responde con el canal {@value #CANAL_EXENTO} y
 * {@link #verificar} acepta la operación sin mirar el código.
 */
@Service
public class OtpOperacionServicio {

    private static final Logger AUDITORIA = LoggerFactory.getLogger("auditoria");
    /** Canal del desafío cuando el usuario no necesita código. */
    public static final String CANAL_EXENTO = "exento";

    private static final String VENCIDO = "El código venció o ya se usó; solicite uno nuevo";

    private final UsuarioRepositorio usuarios;
    private final CodigosMfa codigos;
    private final Map<OperacionSensible, AlmacenMfa> almacenes;
    private final EnvioMfa envio;
    private final LimitesAcceso limites;
    private final Duration vigencia;
    private final int intentosMaximos;
    private final boolean porCorreo;
    private final String canal;
    private final int enviosMaximos;
    private final Duration ventanaEnvios;

    @Autowired
    public OtpOperacionServicio(
            UsuarioRepositorio usuarios, CodigosMfa codigos, StringRedisTemplate redis, EnvioMfa envio,
            LimitesAcceso limites, PropiedadesMs01 ms01, PropiedadesRegistro registro) {
        this(usuarios, codigos, almacenesRedis(redis), envio, limites, ms01, registro);
    }

    OtpOperacionServicio(
            UsuarioRepositorio usuarios, CodigosMfa codigos, Map<OperacionSensible, AlmacenMfa> almacenes,
            EnvioMfa envio, LimitesAcceso limites, PropiedadesMs01 ms01, PropiedadesRegistro registro) {
        this.usuarios = usuarios;
        this.codigos = codigos;
        this.almacenes = new EnumMap<>(almacenes);
        this.envio = envio;
        this.limites = limites;
        this.vigencia = ms01.mfa().vigencia();
        this.intentosMaximos = ms01.mfa().intentosMaximos();
        this.porCorreo = ms01.mfa().porCorreo();
        this.canal = ms01.mfa().canal();
        this.enviosMaximos = registro.enviosMaximos();
        this.ventanaEnvios = registro.ventanaEnvios();
    }

    private static Map<OperacionSensible, AlmacenMfa> almacenesRedis(StringRedisTemplate redis) {
        return Arrays.stream(OperacionSensible.values()).collect(Collectors.toMap(
            Function.identity(), operacion -> new RedisAlmacenMfa(redis, operacion.prefijo()),
            (a, b) -> a, () -> new EnumMap<>(OperacionSensible.class)));
    }

    /**
     * Genera el código, guarda su hash y lo envía. Reemplaza uno anterior de la misma
     * operación (que deja de servir).
     *
     * @throws UsuarioNoEncontradoException si el usuario no existe (404)
     * @throws CuentaNoOperaException si la cuenta no está ACTIVO (403)
     * @throws co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException antes de 60 s (429)
     * @throws EnviosAgotadosException al superar los envíos de la ventana (429)
     * @throws EnvioMfaException si ms08 no pudo enviarlo (503)
     */
    public DesafioMfa solicitar(UUID usuarioId, OperacionSensible operacion, String referencia) {
        Usuario usuario = operable(usuarioId);
        if (usuario.isMfaExento()) {
            AUDITORIA.info("accion=otp-omitido usuario={} operacion={}", usuarioId, operacion);
            return new DesafioMfa(CANAL_EXENTO, "", vigencia.toSeconds());
        }
        limites.esperarEntreEnvios(operacion.prefijo(), usuarioId.toString());
        AlmacenMfa almacen = almacenes.get(operacion);
        if (almacen.registrarEnvio(usuarioId, ventanaEnvios) > enviosMaximos) {
            throw new EnviosAgotadosException();
        }
        String codigo = codigos.generar();
        almacen.guardar(usuarioId, codigos.hash(usuarioId, codigo, contexto(operacion, referencia)), vigencia);
        try {
            envio.enviarCodigo(AutenticacionServicio.destino(usuario, porCorreo), codigo);
        } catch (EnvioMfaException e) {
            almacen.eliminar(usuarioId);
            throw e;
        }
        AUDITORIA.info("accion=otp-emitido usuario={} operacion={}", usuarioId, operacion);
        return new DesafioMfa(canal, AutenticacionServicio.enmascararDestino(usuario, porCorreo),
            vigencia.toSeconds());
    }

    /**
     * Valida y consume el código. Un código incorrecto (o pedido para otra referencia)
     * suma un intento; al agotarlos se invalida.
     *
     * @throws CodigoMfaInvalidoException código incorrecto, con los intentos restantes (401)
     * @throws CodigoMfaVencidoException no hay código vigente: venció, ya se usó o nunca se pidió (401)
     * @throws IntentosMfaAgotadosException se agotaron los intentos (429)
     */
    public void verificar(UUID usuarioId, OperacionSensible operacion, String referencia, String codigo) {
        if (operable(usuarioId).isMfaExento()) {
            AUDITORIA.info("accion=otp-omitido usuario={} operacion={}", usuarioId, operacion);
            return;
        }
        AlmacenMfa almacen = almacenes.get(operacion);
        String hashGuardado = almacen.obtener(usuarioId).orElseThrow(() -> new CodigoMfaVencidoException(VENCIDO));
        if (!codigos.coincide(usuarioId, codigo, contexto(operacion, referencia), hashGuardado)) {
            long intentos = almacen.registrarIntentoFallido(usuarioId);
            int restantes = (int) Math.max(0, intentosMaximos - intentos);
            if (restantes == 0) {
                almacen.eliminar(usuarioId);
                AUDITORIA.warn("accion=otp-agotado usuario={} operacion={}", usuarioId, operacion);
                throw new IntentosMfaAgotadosException("Se agotaron los intentos; solicite un código nuevo");
            }
            throw new CodigoMfaInvalidoException(restantes);
        }
        if (!almacen.consumir(usuarioId)) {
            // Otra verificación lo usó primero: un código sirve para una sola operación.
            throw new CodigoMfaVencidoException(VENCIDO);
        }
        AUDITORIA.info("accion=otp-usado usuario={} operacion={}", usuarioId, operacion);
    }

    private Usuario operable(UUID usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        if (usuario.getEstado() != EstadoUsuario.ACTIVO) {
            throw new CuentaNoOperaException();
        }
        return usuario;
    }

    static String contexto(OperacionSensible operacion, String referencia) {
        return operacion.name() + ":" + referencia;
    }
}
