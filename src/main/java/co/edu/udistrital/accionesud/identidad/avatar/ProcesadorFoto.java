package co.edu.udistrital.accionesud.identidad.avatar;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Valida y vuelve a codificar la foto de perfil (AUD-232). El navegador ya la recortó,
 * escaló a 256 × 256 y aplicó el círculo; aquí no se confía en eso: solo se acepta un PNG de
 * exactamente 256 × 256 con las esquinas transparentes, se vuelve a aplicar la máscara y se
 * escribe un PNG nuevo desde los píxeles (sin metadatos ni bloques extra). Como mucho dos a la
 * vez, para no competir con {@code /auth/verificar}, que pasa por ms01 en cada petición.
 */
@Component
public class ProcesadorFoto {

    public static final int LADO = 256;
    public static final int TAMANO_MAXIMO = 256 * 1024;

    private static final byte[] FIRMA_PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int CONCURRENCIA = 2;

    private final Semaphore turnos = new Semaphore(CONCURRENCIA);

    /** PNG limpio de 256 × 256 con todo lo de fuera del círculo transparente. */
    public byte[] procesar(byte[] archivo) {
        validarEntrada(archivo);
        if (!tomarTurno()) {
            throw new AlmacenNoDisponibleException("Hay demasiadas fotos procesándose; intente de nuevo");
        }
        try {
            BufferedImage original = decodificar(archivo);
            if (!esquinasTransparentes(original)) {
                throw new FotoInvalidaException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "La foto debe venir recortada en círculo con fondo transparente");
            }
            return codificar(enmascarar(original));
        } finally {
            turnos.release();
        }
    }

    private static void validarEntrada(byte[] archivo) {
        if (archivo == null || archivo.length == 0) {
            throw new FotoInvalidaException(HttpStatus.UNPROCESSABLE_CONTENT, "El archivo está vacío");
        }
        if (archivo.length > TAMANO_MAXIMO) {
            throw new FotoInvalidaException(HttpStatus.CONTENT_TOO_LARGE, "La foto supera 256 KB");
        }
        if (!esPng(archivo)) {
            throw new FotoInvalidaException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "La foto debe llegar como PNG");
        }
    }

    private boolean tomarTurno() {
        try {
            return turnos.tryAcquire(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    static boolean esPng(byte[] archivo) {
        if (archivo.length < FIRMA_PNG.length) {
            return false;
        }
        for (int i = 0; i < FIRMA_PNG.length; i++) {
            if (archivo[i] != FIRMA_PNG[i]) {
                return false;
            }
        }
        return true;
    }

    /** Lee primero solo la cabecera: si no es 256 × 256 no se decodifica. */
    private static BufferedImage decodificar(byte[] archivo) {
        ImageReader lector = ImageIO.getImageReadersByFormatName("png").next();
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(archivo))) {
            lector.setInput(entrada, true, true);
            boolean ladoCorrecto = lector.getWidth(0) == LADO && lector.getHeight(0) == LADO;
            if (!ladoCorrecto) {
                throw new FotoInvalidaException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "La foto debe medir exactamente 256 × 256 px");
            }
            return lector.read(0);
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw new FotoInvalidaException(HttpStatus.UNPROCESSABLE_CONTENT, "El PNG está dañado", e);
        } finally {
            lector.dispose();
        }
    }

    private static boolean esquinasTransparentes(BufferedImage imagen) {
        if (!imagen.getColorModel().hasAlpha()) {
            return false;
        }
        int ultimo = LADO - 1;
        int[][] esquinas = {{0, 0}, {ultimo, 0}, {0, ultimo}, {ultimo, ultimo}};
        for (int[] punto : esquinas) {
            if ((imagen.getRGB(punto[0], punto[1]) >>> 24) != 0) {
                return false;
            }
        }
        return true;
    }

    /** Copia los píxeles a un lienzo ARGB nuevo y deja solo el círculo (borde suavizado). */
    static BufferedImage enmascarar(BufferedImage original) {
        BufferedImage mascara = new BufferedImage(LADO, LADO, BufferedImage.TYPE_INT_ARGB);
        Graphics2D lapiz = mascara.createGraphics();
        try {
            lapiz.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            lapiz.fill(new Ellipse2D.Double(0, 0, LADO, LADO));
            lapiz.setComposite(AlphaComposite.SrcIn);
            lapiz.drawImage(original, 0, 0, null);
        } finally {
            lapiz.dispose();
        }
        return mascara;
    }

    private static byte[] codificar(BufferedImage imagen) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream(64 * 1024);
        try {
            ImageIO.write(imagen, "png", salida);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo escribir el PNG", e);
        }
        return salida.toByteArray();
    }
}
