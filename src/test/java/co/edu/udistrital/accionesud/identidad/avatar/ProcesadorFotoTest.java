package co.edu.udistrital.accionesud.identidad.avatar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProcesadorFotoTest {

    private final ProcesadorFoto procesador = new ProcesadorFoto();

    /** Lo que manda el navegador: círculo opaco (rojo) con un hueco transparente en el centro. */
    private static BufferedImage circuloConHueco(int lado) {
        BufferedImage imagen = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
        Graphics2D lapiz = imagen.createGraphics();
        lapiz.setColor(Color.RED);
        lapiz.fill(new Ellipse2D.Double(0, 0, lado, lado));
        lapiz.dispose();
        for (int x = 120; x < 136; x++) {
            for (int y = 120; y < 136; y++) {
                imagen.setRGB(x, y, 0);
            }
        }
        return imagen;
    }

    private static byte[] png(BufferedImage imagen) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);
        return salida.toByteArray();
    }

    private static BufferedImage leer(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    private static int alfa(BufferedImage imagen, int x, int y) {
        return imagen.getRGB(x, y) >>> 24;
    }

    @Test
    void devuelvePngDe256ConEsquinasTransparentesYConservaLaTransparenciaInterior() throws IOException {
        BufferedImage salida = leer(procesador.procesar(png(circuloConHueco(256))));

        assertThat(salida.getWidth()).isEqualTo(256);
        assertThat(salida.getHeight()).isEqualTo(256);
        assertThat(alfa(salida, 0, 0)).isZero();
        assertThat(alfa(salida, 255, 255)).isZero();
        assertThat(alfa(salida, 128, 128)).isZero();
        assertThat(alfa(salida, 128, 40)).isEqualTo(255);
        assertThat(new Color(salida.getRGB(128, 40), true).getRed()).isEqualTo(255);
    }

    /** Inserta un bloque tEXt (metadatos) justo después de IHDR, con su CRC. */
    private static byte[] conMetadatos(byte[] png, String texto) {
        byte[] tipoYDatos = ("tEXt" + texto).getBytes(StandardCharsets.ISO_8859_1);
        CRC32 crc = new CRC32();
        crc.update(tipoYDatos);
        ByteBuffer bloque = ByteBuffer.allocate(12 + tipoYDatos.length - 4);
        bloque.putInt(tipoYDatos.length - 4).put(tipoYDatos).putInt((int) crc.getValue());
        int finIhdr = 8 + 25;
        ByteBuffer salida = ByteBuffer.allocate(png.length + bloque.capacity());
        salida.put(png, 0, finIhdr).put(bloque.array()).put(png, finIhdr, png.length - finIhdr);
        return salida.array();
    }

    @Test
    void laSalidaNoArrastraMetadatosDelOriginal() throws IOException {
        byte[] original = conMetadatos(png(circuloConHueco(256)), "GPS\u00004.60,-74.08");
        assertThat(new String(original, StandardCharsets.ISO_8859_1)).contains("tEXtGPS");

        byte[] salida = procesador.procesar(original);

        assertThat(ProcesadorFoto.esPng(salida)).isTrue();
        assertThat(new String(salida, StandardCharsets.ISO_8859_1)).doesNotContain("tEXt").doesNotContain("GPS");
    }

    @Test
    void rechazaLoQueNoEsPng() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01, 0x02, 0x03, 0x04, 0x05};
        assertThatThrownBy(() -> procesador.procesar(jpeg))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
        assertThatThrownBy(() -> procesador.procesar(new byte[] {1, 2}))
            .isInstanceOf(FotoInvalidaException.class);
    }

    @Test
    void rechazaVacioYDemasiadoGrande() {
        assertThatThrownBy(() -> procesador.procesar(new byte[0]))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT));
        assertThatThrownBy(() -> procesador.procesar(null)).isInstanceOf(FotoInvalidaException.class);
        assertThatThrownBy(() -> procesador.procesar(new byte[ProcesadorFoto.TAMANO_MAXIMO + 1]))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));
    }

    @Test
    void rechazaOtroTamanoSinDecodificarlo() {
        assertThatThrownBy(() -> procesador.procesar(png(circuloConHueco(300))))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getMessage()).contains("256 × 256"));
    }

    @Test
    void rechazaLaFotoSinRecortar() throws IOException {
        BufferedImage cuadrada = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        assertThatThrownBy(() -> procesador.procesar(png(cuadrada)))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getMessage()).contains("círculo"));
        BufferedImage opaca = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        opaca.setRGB(0, 0, 0xFF000000);
        opaca.setRGB(255, 255, 0xFF000000);
        assertThatThrownBy(() -> procesador.procesar(png(opaca))).isInstanceOf(FotoInvalidaException.class);
    }

    @Test
    void rechazaUnPngDanado() throws IOException {
        byte[] bueno = png(circuloConHueco(256));
        byte[] danado = Arrays.copyOf(bueno, 40);
        assertThatThrownBy(() -> procesador.procesar(danado))
            .isInstanceOfSatisfying(FotoInvalidaException.class,
                e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT));
    }
}
