package co.edu.udistrital.accionesud.identidad.jwt;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import co.edu.udistrital.accionesud.identidad.sesion.ValidadorRevocacion;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Llave RS256 de ms01: firma los tokens y se publica en el JWKS para que
 * inf01 y los demás servicios los validen sin consultar a ms01.
 */
@Configuration
public class JwtConfig {

    private static final Logger LOG = LoggerFactory.getLogger(JwtConfig.class);
    private static final int BITS_LLAVE = 2048;

    @Bean
    RSAKey llaveJwt(PropiedadesMs01 propiedades) {
        String pem = propiedades.jwt().llavePrivada();
        try {
            RSAKey sinId = pem == null || pem.isBlank() ? generarLlave() : leerPem(pem);
            return new RSAKey.Builder(sinId).keyIDFromThumbprint().build();
        } catch (GeneralSecurityException | JOSEException | IllegalArgumentException e) {
            throw new IllegalStateException("No se pudo preparar la llave JWT", e);
        }
    }

    @Bean
    JwtEncoder codificadorJwt(RSAKey llaveJwt) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(llaveJwt)));
    }

    @Bean
    JwtDecoder decodificadorJwt(RSAKey llaveJwt, PropiedadesMs01 propiedades, ListaRevocacion revocacion)
            throws JOSEException {
        NimbusJwtDecoder decodificador = NimbusJwtDecoder.withPublicKey(llaveJwt.toRSAPublicKey()).build();
        // Firma, emisor y vigencia; luego la lista de revocación de db05 (logout y versión de sesión).
        List<OAuth2TokenValidator<Jwt>> validadores = List.of(
            JwtValidators.createDefaultWithIssuer(propiedades.jwt().emisor()), new ValidadorRevocacion(revocacion));
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validadores));
        return decodificador;
    }

    private static RSAKey generarLlave() throws GeneralSecurityException {
        LOG.warn("MS01_JWT_LLAVE_PRIVADA vacía: se genera una llave temporal; los tokens no sobreviven un reinicio");
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(BITS_LLAVE);
        var par = generador.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) par.getPublic()).privateKey(par.getPrivate()).build();
    }

    /** Lee un PEM PKCS#8 ({@code -----BEGIN PRIVATE KEY-----}) y deriva la pública. */
    static RSAKey leerPem(String pem) throws GeneralSecurityException {
        String base64 = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace("\\n", "")
            .replaceAll("\\s", "");
        KeyFactory fabrica = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey privada = (RSAPrivateCrtKey) fabrica.generatePrivate(
            new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        RSAPublicKey publica = (RSAPublicKey) fabrica.generatePublic(
            new RSAPublicKeySpec(privada.getModulus(), privada.getPublicExponent()));
        return new RSAKey.Builder(publica).privateKey(privada).build();
    }
}
