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
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
    // S6-36: nombres provisionales; cambiar aquí al acordar la respuesta con ms05.
    public static final String CUENTA_BROKER_ACTUALIZADA = "CuentaBrokerActualizada";
    public static final String ACTUALIZACION_BROKER_RECHAZADA = "ActualizacionBrokerRechazada";

    private static final Pattern ESTADO_CUENTA = Pattern.compile("^[A-Z_]{2,30}$");
    private static final int LARGO_CUENTA = 64;
    private static final int LARGO_MOTIVO = 500;
    private static final Pattern CAMPO_FORMULARIO = Pattern.compile("^[a-zA-Z.]{2,40}$");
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
            default -> procesarSincronizacion(evento);
        };
    }

    private Resultado procesarSincronizacion(EventoRecibido evento) {
        return switch (evento.tipo()) {
            case CUENTA_BROKER_ACTUALIZADA -> sincronizacionBroker(evento, false);
            case ACTUALIZACION_BROKER_RECHAZADA -> sincronizacionBroker(evento, true);
            default -> Resultado.IGNORADO;
        };
    }

    /** Inbox y resolución atómicos. Una respuesta vieja o una segunda respuesta no altera el resultado. */
    private Resultado sincronizacionBroker(EventoRecibido evento, boolean rechazado) {
        int version = evento.enteroPositivo("versionDatos");
        String motivo = rechazado ? evento.texto("motivo").strip() : null;
        if (motivo != null && motivo.length() > 300) {
            throw new EventoInvalidoException("motivo supera el máximo de 300 caracteres");
        }
        Optional<Usuario> usuario = usuarios.bloquearIdentificacion(evento.uuid(USUARIO_ID));
        if (usuario.isEmpty() || !usuario.get().resolverSincronizacionBroker(version, motivo, reloj.instant())) {
            return Resultado.IGNORADO;
        }
        usuarios.save(usuario.get());
        return Resultado.APLICADO;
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

    /**
     * E15: guarda la referencia y el estado de la cuenta en Alpaca. Con {@code estado: REJECTED}
     * (12-nov) no hay cuenta: se guardan el motivo y los campos que el usuario debe corregir.
     */
    private Resultado cuentaBroker(EventoRecibido evento) {
        String estado = evento.texto("estado");
        boolean rechazada = Perfil.RECHAZADA.equals(estado);
        String cuenta = rechazada ? evento.textoOpcional("cuentaExternaId") : evento.texto("cuentaExternaId");
        if (cuenta != null && cuenta.length() > LARGO_CUENTA || !ESTADO_CUENTA.matcher(estado).matches()) {
            throw new EventoInvalidoException("cuentaExternaId o estado fuera del contrato");
        }
        Perfil.RechazoBroker rechazo = rechazada ? rechazoDe(evento) : Perfil.RechazoBroker.NINGUNO;
        Optional<Perfil> perfil = perfiles.findById(evento.uuid(USUARIO_ID));
        if (perfil.isEmpty()
                || !perfil.get().aplicarCuentaBroker(cuenta, estado, rechazo, evento.ocurridoEn(), reloj.instant())) {
            return Resultado.IGNORADO;
        }
        perfiles.save(perfil.get());
        return Resultado.APLICADO;
    }

    /** Motivo (recortado), campos del formulario y si el rechazo es interno. */
    private static Perfil.RechazoBroker rechazoDe(EventoRecibido evento) {
        List<String> campos = evento.textos("campos");
        if (campos.stream().anyMatch(c -> !CAMPO_FORMULARIO.matcher(c).matches())) {
            throw new EventoInvalidoException("campos fuera del contrato");
        }
        String motivo = evento.textoOpcional("motivo");
        return new Perfil.RechazoBroker(
            motivo == null ? null : motivo.substring(0, Math.min(motivo.length(), LARGO_MOTIVO)),
            Set.copyOf(campos), evento.booleanoOpcional("interno"));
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
