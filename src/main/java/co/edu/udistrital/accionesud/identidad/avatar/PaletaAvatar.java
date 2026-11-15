package co.edu.udistrital.accionesud.identidad.avatar;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Color propio del usuario y su avatar predeterminado (AUD-232). El color es
 * {@code PALETA_V1[primerByte(SHA-256(uuid en minúsculas)) mod 16]}: el mismo cálculo del
 * backfill en SQL (V10) y del frontend ({@code core/avatar.ts}).
 */
public final class PaletaAvatar {

    /** Versión de la paleta guardada en {@code usuario_avatar.paleta}. */
    public static final int VERSION = 1;

    /** OKLCH L = 0,52, C = 0,12, tonos cada 22,5°: todos con contraste ≥ 4,9:1 con blanco. */
    public static final List<String> PALETA_V1 = List.of(
        "#A3484B", "#A04E2B", "#975800", "#866300", "#6E6E00", "#4D7726", "#187C49", "#007E68",
        "#007C84", "#00769A", "#196EA9", "#4A64AE", "#695BA9", "#80529A", "#924B84", "#9E4869");

    private static final String PLANTILLA_SVG = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256">\
        <clipPath id="c"><circle cx="128" cy="128" r="128"/></clipPath><g clip-path="url(#c)">\
        <rect width="256" height="256" fill="%s"/><circle cx="128" cy="100" r="48" fill="#FFFFFF"/>\
        <path d="M40 232c0-48.6 39.4-88 88-88s88 39.4 88 88z" fill="#FFFFFF"/></g></svg>
        """;

    private PaletaAvatar() {
    }

    public static String color(UUID usuarioId) {
        byte[] hash = sha256(usuarioId.toString().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        return PALETA_V1.get((hash[0] & 0xFF) % PALETA_V1.size());
    }

    /** SVG circular: ícono blanco sobre el color; las esquinas quedan transparentes. */
    public static String svg(String color) {
        if (!PALETA_V1.contains(color)) {
            throw new IllegalArgumentException("Color fuera de la paleta: " + color);
        }
        return PLANTILLA_SVG.formatted(color).strip();
    }

    static byte[] sha256(byte[] datos) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(datos);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no tiene SHA-256", e);
        }
    }

    /** SHA-256 en hexadecimal (ETag y columna {@code sha256}). */
    public static String hex(byte[] datos) {
        StringBuilder texto = new StringBuilder(64);
        for (byte b : sha256(datos)) {
            texto.append(String.format("%02x", b));
        }
        return texto.toString();
    }
}
