package co.edu.udistrital.accionesud.identidad.mfa;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Genera códigos MFA de 6 dígitos y calcula su HMAC-SHA256 con una pimienta.
 * Un hash simple de 6 dígitos se invierte en milisegundos; con la pimienta,
 * quien lea db05 no puede recuperar el código.
 */
@Component
public class CodigosMfa {

    private static final Logger LOG = LoggerFactory.getLogger(CodigosMfa.class);
    private static final String ALGORITMO = "HmacSHA256";
    private static final int LIMITE = 1_000_000;

    private final SecureRandom aleatorio = new SecureRandom();
    private final byte[] pimienta;

    public CodigosMfa(PropiedadesMs01 propiedades) {
        String configurada = propiedades.mfa().pimienta();
        if (configurada == null || configurada.isBlank()) {
            LOG.warn("MS01_MFA_PIMIENTA vacía: se usa una aleatoria; los códigos pendientes no sobreviven un reinicio");
            this.pimienta = new byte[32];
            aleatorio.nextBytes(this.pimienta);
        } else {
            this.pimienta = configurada.getBytes(StandardCharsets.UTF_8);
        }
    }

    public String generar() {
        return String.format("%06d", aleatorio.nextInt(LIMITE));
    }

    public String hash(UUID usuarioId, String codigo) {
        return firmar(usuarioId + ":" + codigo);
    }

    /**
     * Hash de un código atado a un contexto (la operación y su referencia, p. ej.
     * {@code RETIRO:USD:150.00}): el mismo código con otro contexto no coincide.
     */
    public String hash(UUID usuarioId, String codigo, String contexto) {
        return firmar(usuarioId + ":" + contexto + ":" + codigo);
    }

    /** Comparación en tiempo constante. */
    public boolean coincide(UUID usuarioId, String codigo, String hashGuardado) {
        return iguales(hash(usuarioId, codigo), hashGuardado);
    }

    /** Como {@link #coincide(UUID, String, String)}, con el contexto del código. */
    public boolean coincide(UUID usuarioId, String codigo, String contexto, String hashGuardado) {
        return iguales(hash(usuarioId, codigo, contexto), hashGuardado);
    }

    private static boolean iguales(String calculado, String guardado) {
        return MessageDigest.isEqual(calculado.getBytes(StandardCharsets.UTF_8),
            guardado.getBytes(StandardCharsets.UTF_8));
    }

    private String firmar(String mensaje) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(pimienta, ALGORITMO));
            return HexFormat.of().formatHex(mac.doFinal(mensaje.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }
}
