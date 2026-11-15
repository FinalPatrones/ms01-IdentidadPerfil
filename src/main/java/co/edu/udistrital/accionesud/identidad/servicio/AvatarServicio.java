package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import co.edu.udistrital.accionesud.identidad.avatar.AlmacenAvatares;
import co.edu.udistrital.accionesud.identidad.avatar.AlmacenNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.avatar.AsociacionesMs12;
import co.edu.udistrital.accionesud.identidad.avatar.PaletaAvatar;
import co.edu.udistrital.accionesud.identidad.avatar.ProcesadorFoto;
import co.edu.udistrital.accionesud.identidad.dominio.AvatarUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.TipoAvatar;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.dominio.UsuarioCreado;
import co.edu.udistrital.accionesud.identidad.repositorio.AvatarRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.ContadoresRedis;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Avatar de perfil (AUD-232, HU-13 CA4–CA6). Protocolo en
 * {@code ProyectoFinal/docs/apuntes/2026-11-14-foto-perfil-avatar.md}.
 *
 * <ul>
 *   <li>Al crear un usuario se guarda su color y, después del commit, su SVG en db21; si db21
 *       falla, el reconciliador lo reintenta (el registro nunca falla por eso).</li>
 *   <li>La foto llega recortada desde el navegador; aquí se valida y se vuelve a codificar.</li>
 *   <li>Quién ve la imagen de quién: la propia; el administrador, la de todos; todos, la de un
 *       comisionista; el comisionista, la de sus clientes con asociación vigente en ms12.</li>
 * </ul>
 */
@Service
public class AvatarServicio {

    public static final String SVG = "image/svg+xml";
    public static final String PNG = "image/png";

    private static final Logger LOG = LoggerFactory.getLogger(AvatarServicio.class);
    private static final Duration VENTANA_SUBIDAS = Duration.ofHours(1);
    /** Con @EnableScheduling también existe {@code taskScheduler}: se pide el de tareas por nombre. */
    private static final String EJECUTOR_SPRING = "applicationTaskExecutor";

    private final AvatarRepositorio avatares;
    private final UsuarioRepositorio usuarios;
    private final AlmacenAvatares almacen;
    private final ProcesadorFoto procesador;
    private final AsociacionesMs12 asociaciones;
    private final ContadoresRedis contadores;
    private final PropiedadesAvatares propiedades;
    private final Clock reloj;
    /** Ejecutor de Spring Boot: sube el SVG tras el commit sin demorar la respuesta del registro. */
    private final TaskExecutor ejecutor;

    public AvatarServicio(AvatarRepositorio avatares, UsuarioRepositorio usuarios, AlmacenAvatares almacen,
            ProcesadorFoto procesador, AsociacionesMs12 asociaciones, ContadoresRedis contadores,
            PropiedadesAvatares propiedades, Clock reloj,
            @Qualifier(EJECUTOR_SPRING) TaskExecutor ejecutor) {
        this.avatares = avatares;
        this.usuarios = usuarios;
        this.almacen = almacen;
        this.procesador = procesador;
        this.asociaciones = asociaciones;
        this.contadores = contadores;
        this.propiedades = propiedades;
        this.reloj = reloj;
        this.ejecutor = ejecutor;
    }

    /** Lo que ve el frontend en {@code /usuarios/me}. */
    public record VistaAvatar(TipoAvatar tipo, String color, String url) {
    }

    /** Bytes de la imagen con su tipo y su ETag. */
    public record Imagen(byte[] contenido, String tipoContenido, String etag) {

        @Override
        public boolean equals(Object otro) {
            return otro instanceof Imagen o && Arrays.equals(contenido, o.contenido)
                && Objects.equals(tipoContenido, o.tipoContenido) && Objects.equals(etag, o.etag);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(tipoContenido, etag) + Arrays.hashCode(contenido);
        }

        @Override
        public String toString() {
            return "Imagen[" + tipoContenido + ", " + contenido.length + " bytes, etag=" + etag + "]";
        }
    }

    /** En la misma transacción que crea el usuario (Spring Data publica el evento al guardarlo). */
    @EventListener
    @Transactional
    public void alCrearUsuario(UsuarioCreado evento) {
        obtenerOCrear(evento.usuarioId());
    }

    /**
     * Después del commit sube el SVG en otro hilo (en esta fase una escritura todavía se uniría
     * a la transacción ya confirmada). Si falla queda pendiente para el reconciliador.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void subirTrasCrear(UsuarioCreado evento) {
        ejecutor.execute(() -> {
            try {
                subirPredeterminado(evento.usuarioId());
            } catch (RuntimeException e) {
                LOG.warn("Avatar de {} pendiente de subir a db21: {}", evento.usuarioId(), e.getMessage());
            }
        });
    }

    /** La fila del avatar; si no existe (usuario anterior a V10 sin backfill) la crea. */
    private AvatarUsuario obtenerOCrear(UUID usuarioId) {
        return avatares.findById(usuarioId).orElseGet(() -> avatares.save(
            new AvatarUsuario(usuarioId, PaletaAvatar.color(usuarioId), PaletaAvatar.VERSION, reloj.instant())));
    }

    /**
     * Avatar de otro usuario para un servicio interno (ms12: catálogo, cartera, chat); vacío si
     * el usuario no existe. Quien lo muestre pide la imagen con el JWT del que mira, y
     * {@link #imagen} decide si puede verla.
     */
    @Transactional
    public Optional<VistaAvatar> vistaInterna(UUID usuarioId) {
        return usuarios.existsById(usuarioId) ? Optional.of(vista(usuarioId)) : Optional.empty();
    }

    @Transactional
    public VistaAvatar vista(UUID usuarioId) {
        return vistaDe(obtenerOCrear(usuarioId));
    }

    /**
     * Sube el SVG predeterminado si aún no está en db21. Sin transacción propia: la subida a
     * db21 es externa y cada operación del repositorio se confirma por sí sola.
     */
    public void subirPredeterminado(UUID usuarioId) {
        AvatarUsuario avatar = obtenerOCrear(usuarioId);
        if (avatar.isSubidoABlob() || !almacen.disponible()) {
            return;
        }
        almacen.subir(AvatarUsuario.blobPredeterminado(usuarioId, avatar.getPaleta()),
            PaletaAvatar.svg(avatar.getColor()).getBytes(StandardCharsets.UTF_8), SVG);
        avatar.marcarSubido();
        avatares.save(avatar);
    }

    /** {@code PUT /usuarios/me/avatar}. */
    @Transactional
    public VistaAvatar subirFoto(UUID usuarioId, byte[] archivo) {
        String llave = "avatar:subidas:" + usuarioId;
        if (contadores.incrementar(llave, VENTANA_SUBIDAS) > propiedades.subidasPorHora()) {
            throw new DemasiadosIntentosException(
                "Demasiados cambios de foto; intente más tarde", contadores.restante(llave));
        }
        byte[] limpia = procesador.procesar(archivo);
        if (!almacen.disponible()) {
            throw new AlmacenNoDisponibleException("El almacenamiento de fotos no está configurado");
        }
        AvatarUsuario avatar = obtenerOCrear(usuarioId);
        String blob = avatar.siguienteBlobFoto();
        almacen.subir(blob, limpia, PNG);
        borrarDespues(avatar.ponerFoto(blob, PaletaAvatar.hex(limpia), reloj.instant()));
        return vistaDe(avatares.save(avatar));
    }

    /** {@code DELETE /usuarios/me/avatar}: vuelve al ícono de color. */
    @Transactional
    public VistaAvatar quitarFoto(UUID usuarioId) {
        AvatarUsuario avatar = obtenerOCrear(usuarioId);
        borrarDespues(avatar.quitarFoto(reloj.instant()));
        return vistaDe(avatares.save(avatar));
    }

    /**
     * {@code GET /usuarios/{id}/avatar}. Sin permiso responde como si no existiera.
     *
     * @param roles roles del solicitante según el JWT
     */
    @Transactional
    public Imagen imagen(UUID solicitante, Set<Rol> roles, UUID usuarioId) {
        Usuario dueno = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        if (!puedeVer(solicitante, roles, dueno)) {
            throw new UsuarioNoEncontradoException();
        }
        AvatarUsuario avatar = obtenerOCrear(usuarioId);
        if (avatar.getTipo() == TipoAvatar.FOTO) {
            return new Imagen(almacen.leer(avatar.getBlobVigente()), PNG, avatar.getSha256());
        }
        // El SVG es determinista: se genera aquí en vez de pedirlo a db21.
        byte[] svg = PaletaAvatar.svg(avatar.getColor()).getBytes(StandardCharsets.UTF_8);
        return new Imagen(svg, SVG, avatar.versionUrl() + "-" + avatar.getColor().substring(1));
    }

    boolean puedeVer(UUID solicitante, Set<Rol> roles, Usuario dueno) {
        if (dueno.getId().equals(solicitante) || roles.contains(Rol.ADMINISTRADOR)
                || dueno.getRoles().contains(Rol.COMISIONISTA)) {
            return true;
        }
        return roles.contains(Rol.COMISIONISTA) && asociaciones.vigente(solicitante, dueno.getId());
    }

    /** Sube los SVG pendientes (registros con db21 caído y el backfill de V10). */
    @Scheduled(fixedDelayString = "${ms01.avatares.reconciliar-cada:5m}", initialDelayString = "1m")
    public void reconciliar() {
        if (!almacen.disponible()) {
            return;
        }
        int subidos = 0;
        for (AvatarUsuario avatar : avatares.findBySubidoABlobFalse(PageRequest.of(0, propiedades.lote()))) {
            try {
                subirPredeterminado(avatar.getUsuarioId());
                subidos++;
            } catch (RuntimeException e) {
                LOG.warn("No se pudo subir el avatar de {}: {}", avatar.getUsuarioId(), e.getMessage());
                break;
            }
        }
        if (subidos > 0) {
            LOG.info("Reconciliador de avatares: {} subidos a db21", subidos);
        }
    }

    private VistaAvatar vistaDe(AvatarUsuario avatar) {
        return new VistaAvatar(avatar.getTipo(), avatar.getColor(),
            "/api/usuarios/" + avatar.getUsuarioId() + "/avatar?v=" + avatar.versionUrl());
    }

    /** Borra la foto reemplazada cuando la transacción ya se confirmó (mejor esfuerzo). */
    private void borrarDespues(String blob) {
        if (blob == null) {
            return;
        }
        Runnable borrar = () -> {
            try {
                almacen.borrar(blob);
            } catch (RuntimeException e) {
                LOG.warn("No se pudo borrar {} de db21: {}", blob, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    borrar.run();
                }
            });
        } else {
            borrar.run();
        }
    }
}
