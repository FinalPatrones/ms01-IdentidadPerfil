package co.edu.udistrital.accionesud.identidad.mfa;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Códigos MFA pendientes (db05). Solo guarda el hash, nunca el código. */
public interface AlmacenMfa {

    /** Reemplaza el código anterior y reinicia los intentos. */
    void guardar(UUID usuarioId, String hashCodigo, Duration vigencia);

    Optional<String> obtener(UUID usuarioId);

    /** Suma un intento fallido y devuelve el total acumulado para el código vigente. */
    long registrarIntentoFallido(UUID usuarioId);

    void eliminar(UUID usuarioId);
}
