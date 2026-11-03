package co.edu.udistrital.accionesud.identidad.eventos;

import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.InboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.EstadoServicio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Efecto de los eventos que consume ms01 (contratos E15, E20, E21, E28, E29). Cada
 * evento se registra en {@code inbox} en la misma transacción que su efecto: una
 * entrega repetida no hace nada. Los eventos más viejos que el último cambio
 * aplicado se descartan (no se garantiza el orden entre eventos distintos).
 */
@Service
public class ProcesadorEventos {

    public static final String USUARIO_RESTRINGIDO = "UsuarioRestringido";
    public static final String RESTRICCION_LEVANTADA = "RestriccionLevantada";
    public static final String SUSCRIPCION_ACTIVADA = "SuscripcionActivada";
    public static final String SUSCRIPCION_CANCELADA = "SuscripcionCancelada";
    public static final String CUENTA_BROKER_CREADA = "CuentaBrokerCreada";

    private static final Pattern ESTADO_CUENTA = Pattern.compile("^[A-Z_]{2,30}$");
    private static final int LARGO_CUENTA = 64;
    private static final String USUARIO_ID = "usuarioId";
    private static final String PERIODO_FIN = "periodoFin";

    private final InboxRepositorio inbox;
    private final UsuarioRepositorio usuarios;
    private final PerfilRepositorio perfiles;
    private final EstadoServicio estados;
    private final SesionServicio sesiones;
    private final Clock reloj;

    public ProcesadorEventos(InboxRepositorio inbox, UsuarioRepositorio usuarios, PerfilRepositorio perfiles,
            EstadoServicio estados, SesionServicio sesiones, Clock reloj) {
        this.inbox = inbox;
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.estados = estados;
        this.sesiones = sesiones;
        this.reloj = reloj;
    }

    /**
     * @throws EventoInvalidoException si faltan campos del contrato (el mensaje va a la DLQ)
     */
    @Transactional
    public Resultado procesar(EventoRecibido evento) {
        if (inbox.registrar(evento.eventId(), evento.tipo(), reloj.instant()) == 0) {
            return Resultado.REPETIDO;
        }
        return switch (evento.tipo()) {
            case USUARIO_RESTRINGIDO -> restringir(evento);
            case RESTRICCION_LEVANTADA -> levantarRestriccion(evento);
            case SUSCRIPCION_ACTIVADA -> premium(evento, evento.instante(PERIODO_FIN));
            case SUSCRIPCION_CANCELADA -> premium(evento,
                evento.booleano("cancelarAlFinal") ? evento.instante(PERIODO_FIN) : evento.ocurridoEn());
            case CUENTA_BROKER_CREADA -> cuentaBroker(evento);
            default -> Resultado.IGNORADO;
        };
    }

    /** E28: ACTIVO → OPERACIONES_RESTRINGIDAS y publica E03 (sin actor: viene de ms09). */
    private Resultado restringir(EventoRecibido evento) {
        String motivo = evento.texto("motivo");
        return usuarioVigente(evento, EstadoUsuario.ACTIVO)
            .map(u -> aplicado(estados.cambiar(u, EstadoUsuario.OPERACIONES_RESTRINGIDAS, motivo, null)))
            .orElse(Resultado.IGNORADO);
    }

    /** E29: OPERACIONES_RESTRINGIDAS → ACTIVO y publica E03. */
    private Resultado levantarRestriccion(EventoRecibido evento) {
        String motivo = evento.textoOpcional("motivo");
        return usuarioVigente(evento, EstadoUsuario.OPERACIONES_RESTRINGIDAS)
            .map(u -> aplicado(estados.cambiar(u, EstadoUsuario.ACTIVO,
                motivo == null ? "Restricción levantada" : motivo, null)))
            .orElse(Resultado.IGNORADO);
    }

    /** El usuario en el estado esperado y sin un cambio de estado más reciente que el evento. */
    private Optional<Usuario> usuarioVigente(EventoRecibido evento, EstadoUsuario esperado) {
        return usuarios.findById(evento.uuid(USUARIO_ID))
            .filter(u -> u.getEstado() == esperado)
            .filter(u -> !evento.ocurridoEn().isBefore(u.getEstadoCambiadoEn()));
    }

    /** E20/E21: proyecta {@code premium_hasta} y revoca los tokens para que el siguiente lo refleje. */
    private Resultado premium(EventoRecibido evento, Instant hasta) {
        Optional<Perfil> perfil = perfiles.findById(evento.uuid(USUARIO_ID));
        if (perfil.isEmpty() || !perfil.get().aplicarPremium(hasta, evento.ocurridoEn(), reloj.instant())) {
            return Resultado.IGNORADO;
        }
        perfiles.save(perfil.get());
        usuarios.findById(perfil.get().getUsuarioId()).ifPresent(sesiones::invalidarAccesos);
        return Resultado.APLICADO;
    }

    /** E15: guarda la referencia y el estado de la cuenta en Alpaca. */
    private Resultado cuentaBroker(EventoRecibido evento) {
        String cuenta = evento.texto("cuentaExternaId");
        String estado = evento.texto("estado");
        if (cuenta.length() > LARGO_CUENTA || !ESTADO_CUENTA.matcher(estado).matches()) {
            throw new EventoInvalidoException("cuentaExternaId o estado fuera del contrato");
        }
        Optional<Perfil> perfil = perfiles.findById(evento.uuid(USUARIO_ID));
        if (perfil.isEmpty()
                || !perfil.get().aplicarCuentaBroker(cuenta, estado, evento.ocurridoEn(), reloj.instant())) {
            return Resultado.IGNORADO;
        }
        perfiles.save(perfil.get());
        return Resultado.APLICADO;
    }

    private static Resultado aplicado(boolean cambio) {
        return cambio ? Resultado.APLICADO : Resultado.IGNORADO;
    }

    /** Qué pasó con el evento (para el log). */
    public enum Resultado {
        APLICADO,
        IGNORADO,
        REPETIDO
    }
}
