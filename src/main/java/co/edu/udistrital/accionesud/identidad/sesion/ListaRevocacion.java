package co.edu.udistrital.accionesud.identidad.sesion;

import java.time.Duration;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Revocación de access tokens antes de que venzan (db05, {@code jwt:deny:*}):
 * un token concreto (logout) o todos los de un usuario con versión de sesión menor.
 */
public interface ListaRevocacion {

    /** {@code restante}: lo que le queda de vida al token; después la entrada sobra. */
    void revocarToken(String jti, Duration restante);

    boolean tokenRevocado(String jti);

    /**
     * Los tokens del usuario con claim {@code sv} menor que {@code version} dejan de
     * valer. Basta con guardarlo lo que dura un access token.
     */
    void fijarVersionMinima(UUID usuarioId, int version, Duration vigencia);

    OptionalLong versionMinima(UUID usuarioId);
}
