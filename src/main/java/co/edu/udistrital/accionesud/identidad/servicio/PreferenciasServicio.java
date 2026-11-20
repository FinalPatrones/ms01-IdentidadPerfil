package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.EventoNotificable;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaVisualizacion;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaNotificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaOperacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaVisualizacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Preferencias del usuario (HU-12, HU-14, HU-15 · RF-18 · RF-26 · CU-14). Sin
 * fila propia rigen las predeterminadas. Las de notificación y los intereses se
 * replican a ms08 y ms10 con {@code PreferenciasActualizadas} (E02, {@code /soporte}),
 * que lleva la foto completa.
 */
@Service
public class PreferenciasServicio {

    public static final String EVENTO_PREFERENCIAS = "PreferenciasActualizadas";

    private final UsuarioRepositorio usuarios;
    private final PerfilRepositorio perfiles;
    private final PreferenciaNotificacionRepositorio filasNotificacion;
    private final PreferenciaVisualizacionRepositorio filasVisualizacion;
    private final PreferenciaOperacionRepositorio filasOperacion;
    private final OutboxRepositorio outbox;
    private final FabricaEventos eventos;
    private final Clock reloj;

    public PreferenciasServicio(
            UsuarioRepositorio usuarios, PerfilRepositorio perfiles, PreferenciaNotificacionRepositorio notificaciones,
            PreferenciaVisualizacionRepositorio visualizaciones, PreferenciaOperacionRepositorio operaciones,
            OutboxRepositorio outbox, FabricaEventos eventos, Clock reloj) {
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.filasNotificacion = notificaciones;
        this.filasVisualizacion = visualizaciones;
        this.filasOperacion = operaciones;
        this.outbox = outbox;
        this.eventos = eventos;
        this.reloj = reloj;
    }

    // Notificaciones -----------------------------------------------------------

    /** Todos los eventos del catálogo con sus canales (vacío = no se notifica). */
    @Transactional(readOnly = true)
    public PreferenciasNotificacion notificaciones(UUID usuarioId) {
        return notificaciones(buscar(usuarioId));
    }

    /**
     * Reemplaza las preferencias (HU-12 CA1). Los eventos que no lleguen quedan sin
     * canales. Publica E02 en la misma transacción (CA2).
     */
    @Transactional
    public PreferenciasNotificacion reemplazarNotificaciones(
            UUID usuarioId, Map<EventoNotificable, Set<CanalNotificacion>> elegidas) {
        Usuario usuario = buscar(usuarioId);
        Instant ahora = reloj.instant();
        filasNotificacion.borrarDeUsuario(usuarioId);
        List<PreferenciaNotificacion> filas = new ArrayList<>();
        elegidas.forEach((evento, canales) ->
            canales.forEach(canal -> filas.add(new PreferenciaNotificacion(usuarioId, evento, canal))));
        filasNotificacion.saveAll(filas);
        usuario.marcarNotificacionesPersonalizadas(ahora);
        usuarios.save(usuario);
        PreferenciasNotificacion resultado = new PreferenciasNotificacion(true, completar(elegidas));
        publicar(usuario, resultado, perfiles.findById(usuarioId).orElse(null), ahora);
        return resultado;
    }

    /** Quita un canal de todos los eventos (al desvincularlo). Si cambió algo, publica E02. */
    @Transactional
    public void quitarCanal(UUID usuarioId, CanalNotificacion canal) {
        Usuario usuario = buscar(usuarioId);
        if (filasNotificacion.borrarCanalDeUsuario(usuarioId, canal) > 0) {
            publicar(usuario, notificaciones(usuario), perfiles.findById(usuarioId).orElse(null), reloj.instant());
        }
    }

    /** Deja E02 en el outbox con la foto actual de notificaciones, intereses y nivel bursátil. */
    void publicar(Usuario usuario, PreferenciasNotificacion preferencias, Perfil perfil, Instant ahora) {
        List<Map<String, Object>> lista = new ArrayList<>();
        preferencias.porEvento().forEach((evento, canales) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("evento", evento.name());
            item.put("canales", canales.stream().map(CanalNotificacion::name).sorted().toList());
            lista.add(item);
        });
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("usuarioId", usuario.getId().toString());
        datos.put("notificaciones", lista);
        datos.put("interesesMercado", perfil == null ? List.of() : List.copyOf(perfil.getInteresesMercado()));
        datos.put("interesesSector", perfil == null ? List.of() : List.copyOf(perfil.getInteresesSector()));
        // Nivel bursátil declarado: ms10 separa principiantes y experimentados en el dashboard de la junta.
        datos.put("nivelExperiencia", perfil == null || perfil.getNivel() == null ? null : perfil.getNivel().name());
        outbox.save(eventos.nuevo(EVENTO_PREFERENCIAS, "Usuario", usuario.getId(), datos, ahora));
    }

    PreferenciasNotificacion notificaciones(Usuario usuario) {
        if (!usuario.isNotificacionesPersonalizadas()) {
            return PreferenciasNotificacion.predeterminadas();
        }
        Map<EventoNotificable, Set<CanalNotificacion>> elegidas = new EnumMap<>(EventoNotificable.class);
        for (PreferenciaNotificacion fila : filasNotificacion.deUsuario(usuario.getId())) {
            elegidas.computeIfAbsent(fila.getEvento(), e -> EnumSet.noneOf(CanalNotificacion.class))
                .add(fila.getCanal());
        }
        return new PreferenciasNotificacion(true, completar(elegidas));
    }

    private static Map<EventoNotificable, Set<CanalNotificacion>> completar(
            Map<EventoNotificable, Set<CanalNotificacion>> elegidas) {
        Map<EventoNotificable, Set<CanalNotificacion>> todos = new TreeMap<>();
        for (EventoNotificable evento : EventoNotificable.values()) {
            Set<CanalNotificacion> canales = elegidas.get(evento);
            todos.put(evento, canales == null || canales.isEmpty()
                ? EnumSet.noneOf(CanalNotificacion.class) : EnumSet.copyOf(canales));
        }
        return todos;
    }

    // Visualización ------------------------------------------------------------

    @Transactional(readOnly = true)
    public PreferenciaVisualizacion.Valores visualizacion(UUID usuarioId) {
        buscar(usuarioId);
        return filasVisualizacion.findById(usuarioId).map(PreferenciaVisualizacion::valores)
            .orElse(PreferenciaVisualizacion.Valores.PREDETERMINADOS);
    }

    /** HU-15 CA1. El umbral solo existe si se ocultan los activos de menor peso. */
    @Transactional
    public PreferenciaVisualizacion.Valores reemplazarVisualizacion(
            UUID usuarioId, PreferenciaVisualizacion.Valores valores) {
        buscar(usuarioId);
        if (valores.ocultarMenorPeso() && valores.umbralPesoPct() == null) {
            throw new DatosRegistroInvalidosException(Map.of(
                "umbralPesoPct", "es obligatorio cuando se ocultan los activos de menor peso"));
        }
        if (!valores.ocultarMenorPeso() && valores.umbralPesoPct() != null) {
            throw new DatosRegistroInvalidosException(Map.of(
                "umbralPesoPct", "solo aplica cuando se ocultan los activos de menor peso"));
        }
        PreferenciaVisualizacion fila = filasVisualizacion.findById(usuarioId)
            .orElseGet(() -> new PreferenciaVisualizacion(usuarioId));
        fila.actualizar(valores, reloj.instant());
        filasVisualizacion.save(fila);
        return fila.valores();
    }

    // Operaciones --------------------------------------------------------------

    @Transactional(readOnly = true)
    public PreferenciaOperacion.Valores operaciones(UUID usuarioId) {
        buscar(usuarioId);
        return filasOperacion.findById(usuarioId).map(PreferenciaOperacion::valores)
            .orElse(PreferenciaOperacion.Valores.PREDETERMINADOS);
    }

    /**
     * HU-14 CA2: el umbral de doble autorización solo existe si está activa y no
     * puede superar el límite diario.
     */
    @Transactional
    public PreferenciaOperacion.Valores reemplazarOperaciones(UUID usuarioId, PreferenciaOperacion.Valores valores) {
        buscar(usuarioId);
        validarOperaciones(valores);
        PreferenciaOperacion fila = filasOperacion.findById(usuarioId)
            .orElseGet(() -> new PreferenciaOperacion(usuarioId));
        fila.actualizar(valores, reloj.instant());
        filasOperacion.save(fila);
        return fila.valores();
    }

    static void validarOperaciones(PreferenciaOperacion.Valores valores) {
        BigDecimal umbral = valores.umbralDobleAutUsd();
        String error = null;
        if (valores.dobleAutorizacion() == (umbral == null)) {
            error = valores.dobleAutorizacion()
                ? "es obligatorio cuando la doble autorización está activa"
                : "solo aplica cuando la doble autorización está activa";
        } else if (superaLimite(umbral, valores.limiteDiarioUsd())) {
            error = "no puede superar el límite diario";
        }
        if (error != null) {
            throw new DatosRegistroInvalidosException(Map.of("umbralDobleAutUsd", error));
        }
    }

    private static boolean superaLimite(BigDecimal umbral, BigDecimal limite) {
        return umbral != null && limite != null && umbral.compareTo(limite) > 0;
    }

    private Usuario buscar(UUID usuarioId) {
        return usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
    }

    /**
     * Preferencias de notificación con todos los eventos del catálogo.
     *
     * @param personalizadas falso mientras rigen las predeterminadas (todo por EMAIL)
     */
    public record PreferenciasNotificacion(
            boolean personalizadas, Map<EventoNotificable, Set<CanalNotificacion>> porEvento) {

        public static PreferenciasNotificacion predeterminadas() {
            Map<EventoNotificable, Set<CanalNotificacion>> todos = new TreeMap<>();
            for (EventoNotificable evento : EventoNotificable.values()) {
                todos.put(evento, EnumSet.of(CanalNotificacion.EMAIL));
            }
            return new PreferenciasNotificacion(false, todos);
        }
    }
}
