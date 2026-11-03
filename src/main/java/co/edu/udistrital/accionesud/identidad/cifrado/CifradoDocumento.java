package co.edu.udistrital.accionesud.identidad.cifrado;

import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cifrado en reposo del número de documento (db01). AES-256-GCM con IV aleatorio
 * para el valor y HMAC-SHA256 determinista (la "huella") para la unicidad. Las dos
 * llaves se derivan de {@code SECRET_APP} (convención §8 de repositorios/CLAUDE.md);
 * cambiar ese secreto deja ilegibles los documentos guardados.
 *
 * <p>Sin secreto el servicio no arranca, salvo con
 * {@code ms01.documento.permitir-llave-temporal=true} (solo pruebas): una llave
 * aleatoria perdería los documentos al reiniciar.
 */
@Component
public class CifradoDocumento {

    private static final Logger LOG = LoggerFactory.getLogger(CifradoDocumento.class);
    private static final String HMAC = "HmacSHA256";
    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final int BYTES_IV = 12;
    private static final int BITS_ETIQUETA = 128;
    private static final int BYTES_LLAVE = 32;
    private static final String PROPOSITO_CIFRADO = "ms01/documento/cifrado";
    private static final String PROPOSITO_HUELLA = "ms01/documento/huella";

    private final SecureRandom aleatorio = new SecureRandom();
    private final SecretKeySpec llaveCifrado;
    private final SecretKeySpec llaveHuella;

    public CifradoDocumento(
            @Value("${ms01.documento.secreto:}") String secreto,
            @Value("${ms01.documento.permitir-llave-temporal:false}") boolean permitirTemporal) {
        byte[] base;
        if (secreto == null || secreto.isBlank()) {
            if (!permitirTemporal) {
                throw new IllegalStateException(
                    "Falta SECRET_APP (o MS01_DOCUMENTO_SECRETO): sin él no se puede cifrar el número de documento");
            }
            LOG.warn("Cifrado del documento con llave temporal: lo cifrado no se podrá leer tras reiniciar");
            base = new byte[BYTES_LLAVE];
            aleatorio.nextBytes(base);
        } else {
            base = secreto.getBytes(StandardCharsets.UTF_8);
        }
        // Dos llaves independientes derivadas del secreto (HMAC-SHA256 con el propósito).
        byte[] bytesCifrado = derivar(base, PROPOSITO_CIFRADO);
        byte[] bytesHuella = derivar(base, PROPOSITO_HUELLA);
        this.llaveCifrado = new SecretKeySpec(bytesCifrado, "AES");
        this.llaveHuella = new SecretKeySpec(bytesHuella, HMAC);
    }

    /** Base64 de IV (12 bytes) + texto cifrado con su etiqueta GCM. */
    public String cifrar(String numero) {
        byte[] iv = new byte[BYTES_IV];
        aleatorio.nextBytes(iv);
        try {
            Cipher cifrador = Cipher.getInstance(AES_GCM);
            cifrador.init(Cipher.ENCRYPT_MODE, llaveCifrado, new GCMParameterSpec(BITS_ETIQUETA, iv));
            byte[] cifrado = cifrador.doFinal(normalizar(numero).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el documento", e);
        }
    }

    public String descifrar(String guardado) {
        byte[] datos = Base64.getDecoder().decode(guardado);
        try {
            Cipher cifrador = Cipher.getInstance(AES_GCM);
            cifrador.init(Cipher.DECRYPT_MODE, llaveCifrado, new GCMParameterSpec(BITS_ETIQUETA, datos, 0, BYTES_IV));
            return new String(cifrador.doFinal(datos, BYTES_IV, datos.length - BYTES_IV), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar el documento (¿cambió SECRET_APP?)", e);
        }
    }

    /** HMAC del tipo y el número normalizado: igual para el mismo documento, sin revelarlo. */
    public String huella(TipoDocumento tipo, String numero) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(llaveHuella);
            return HexFormat.of().formatHex(
                mac.doFinal((tipo.name() + ":" + normalizar(numero)).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }

    /** Sin espacios a los lados y en mayúsculas (los pasaportes traen letras). */
    static String normalizar(String numero) {
        return numero.trim().toUpperCase(Locale.ROOT);
    }

    private static byte[] derivar(byte[] base, String proposito) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(base, HMAC));
            return mac.doFinal(proposito.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }
}
