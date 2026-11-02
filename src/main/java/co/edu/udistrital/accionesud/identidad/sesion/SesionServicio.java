package co.edu.udistrital.accionesud.identidad.sesion;

import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.dominio.RefreshToken;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.RefreshTokenRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sesiones (HU-07, HU-11): access token de 15 min y refresh token rotativo de un
 * solo uso (tabla {@code refresh_token}, solo el hash). Revocación en dos niveles:
 * un access token concreto en {@code jwt:deny:{jti}} (logout) y todos los de un
 * usuario subiendo su {@code version_sesion} (cambio de contraseña, rol o estado).
 */
@Service
public class SesionServicio {

    private static final Logger LOG = LoggerFactory.getLogger(SesionServicio.class);
    private static final int BYTES_REFRESH = 32;

    private final SecureRandom aleatorio = new SecureRandom();
    private final RefreshTokenRepositorio refreshTokens;
    private final UsuarioRepositorio usuarios;
    private final PerfilRepositorio perfiles;
    private final EmisorTokens emisor;
    private final ListaRevocacion revocacion;
    private final Duration duracionRefresh;
    private final Clock reloj;

    public SesionServicio(
            RefreshTokenRepositorio refreshTokens, UsuarioRepositorio usuarios, PerfilRepositorio perfiles,
            EmisorTokens emisor, ListaRevocacion revocacion, PropiedadesSesion propiedades, Clock reloj) {
        this.refreshTokens = refreshTokens;
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.emisor = emisor;
        this.revocacion = revocacion;
        this.duracionRefresh = propiedades.refreshDuracion();
        this.reloj = reloj;
    }

    /** Tras el MFA: access token y un refresh token nuevo. */
    @Transactional
    public SesionEmitida iniciar(Usuario usuario) {
        Instant ahora = reloj.instant();
        String refresh = nuevoRefresh(usuario.getId(), ahora).valor();
        return new SesionEmitida(emitirAcceso(usuario, ahora), refresh, duracionRefresh);
    }

    /**
     * Rota el refresh token: el presentado queda revocado y apunta al nuevo. Si llega
     * uno ya rotado alguien lo copió: se revocan todas las sesiones del usuario.
     * El access token nuevo lleva los roles, el estado y el premium actuales.
     */
    @Transactional(noRollbackFor = SesionInvalidaException.class)
    public SesionEmitida refrescar(String refresh) {
        if (refresh == null || refresh.isBlank()) {
            throw new SesionInvalidaException();
        }
        Instant ahora = reloj.instant();
        RefreshToken actual = refreshTokens.buscarParaRotar(hash(refresh))
            .orElseThrow(SesionInvalidaException::new);
        Usuario usuario = usuarios.findById(actual.getUsuarioId()).orElseThrow(SesionInvalidaException::new);
        if (actual.fueRotado()) {
            LOG.warn("Reuso de un refresh token rotado del usuario {}: se revocan todas sus sesiones", usuario.getId());
            revocarTodas(usuario);
            throw new SesionInvalidaException();
        }
        if (!actual.vigente(ahora) || !usuario.getEstado().permiteSesion()) {
            throw new SesionInvalidaException();
        }
        Nuevo nuevo = nuevoRefresh(usuario.getId(), ahora);
        actual.rotar(nuevo.id(), ahora);
        refreshTokens.save(actual);
        return new SesionEmitida(emitirAcceso(usuario, ahora), nuevo.valor(), duracionRefresh);
    }

    /** Logout (HU-11 CA3): revoca el access token presentado y, si llega, su refresh token. */
    @Transactional
    public void cerrar(Jwt acceso, String refresh) {
        Instant ahora = reloj.instant();
        if (acceso.getId() != null && acceso.getExpiresAt() != null) {
            String jti = acceso.getId();
            Duration restante = Duration.between(ahora, acceso.getExpiresAt());
            despuesDeConfirmar(() -> revocacion.revocarToken(jti, restante));
        }
        if (refresh != null && !refresh.isBlank()) {
            UUID usuarioId = UUID.fromString(acceso.getSubject());
            refreshTokens.buscarPorHash(hash(refresh))
                .filter(r -> r.getUsuarioId().equals(usuarioId))
                .ifPresent(r -> {
                    r.revocar(ahora);
                    refreshTokens.save(r);
                });
        }
    }

    /**
     * Cierra todas las sesiones: revoca los refresh tokens y sube la versión de
     * sesión (cambio de contraseña, desactivación o reuso detectado).
     */
    @Transactional
    public void revocarTodas(Usuario usuario) {
        refreshTokens.revocarTodos(usuario.getId(), reloj.instant());
        invalidarAccesos(usuario);
    }

    /**
     * Invalida los access tokens emitidos hasta ahora sin tocar los refresh tokens:
     * el siguiente refresco trae los roles, el estado o el premium nuevos (HU-09 CA1).
     * La versión se publica en db05 solo si la transacción confirma.
     */
    @Transactional
    public void invalidarAccesos(Usuario usuario) {
        int version = usuario.revocarSesiones();
        usuarios.save(usuario);
        UUID id = usuario.getId();
        Duration vigencia = emisor.getDuracion();
        despuesDeConfirmar(() -> revocacion.fijarVersionMinima(id, version, vigencia));
    }

    private TokenAcceso emitirAcceso(Usuario usuario, Instant ahora) {
        // Los usuarios internos no tienen perfil: nunca son premium.
        boolean premium = perfiles.findById(usuario.getId()).map(p -> p.esPremium(ahora)).orElse(false);
        return emisor.emitir(usuario, premium);
    }

    private Nuevo nuevoRefresh(UUID usuarioId, Instant ahora) {
        byte[] bytes = new byte[BYTES_REFRESH];
        aleatorio.nextBytes(bytes);
        String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = refreshTokens.save(
            new RefreshToken(usuarioId, hash(valor), ahora, ahora.plus(duracionRefresh)));
        return new Nuevo(token.getId(), valor);
    }

    /** SHA-256 en hexadecimal: el refresh token tiene 256 bits aleatorios, no necesita sal. */
    static String hash(String valor) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    /** Ejecuta la acción al confirmar la transacción (o ya, si no hay una activa). */
    static void despuesDeConfirmar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }

    private record Nuevo(UUID id, String valor) {
    }

    /** Access token para el cuerpo y refresh token para la cookie HttpOnly. */
    public record SesionEmitida(TokenAcceso acceso, String refresh, Duration duracionRefresh) {

        @Override
        public String toString() {
            return "SesionEmitida[***]";
        }
    }
}
