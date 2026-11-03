package co.edu.udistrital.accionesud.identidad.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/** JwtConfig y EmisorTokens juntos: lo que se firma debe poder validarse. */
class JwtTest {

    private final JwtConfig config = new JwtConfig();

    private static PropiedadesMs01 conLlave(String pem, String emisor) {
        PropiedadesMs01 base = Fixtures.propiedades();
        return new PropiedadesMs01(
            new PropiedadesMs01.Jwt(emisor, Duration.ofMinutes(15), pem), base.mfa(), base.ms08());
    }

    @Test
    void emiteUnTokenQueElDecodificadorAcepta() throws Exception {
        PropiedadesMs01 propiedades = Fixtures.propiedades();
        RSAKey llave = config.llaveJwt(propiedades);
        EmisorTokens emisor = new EmisorTokens(
            config.codificadorJwt(llave), llave, propiedades, Clock.systemUTC());
        Usuario ana = Fixtures.usuario("hash");

        TokenAcceso token = emisor.emitir(ana, true);
        Jwt jwt = config.decodificadorJwt(llave, propiedades, Fixtures.sinRevocaciones()).decode(token.accessToken());

        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(token.expiraEn()).isEqualTo(900);
        assertThat(jwt.getSubject()).isEqualTo(ana.getId().toString());
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("acciones-ud-ms01");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("INVERSIONISTA");
        assertThat(jwt.getClaimAsString("estado")).isEqualTo("ACTIVO");
        assertThat(jwt.getClaimAsString("nombre")).isEqualTo("Ana Pérez");
        assertThat(jwt.getClaimAsBoolean("premium")).isTrue();
        assertThat(jwt.getClaims().get("sv")).isEqualTo(0L);
        assertThat(jwt.getId()).isNotBlank();
        assertThat(jwt.getHeaders()).containsEntry("kid", llave.getKeyID()).containsEntry("alg", "RS256");
    }

    @Test
    void rechazaUnTokenDeOtroEmisor() throws Exception {
        PropiedadesMs01 propiedades = Fixtures.propiedades();
        RSAKey llave = config.llaveJwt(propiedades);
        EmisorTokens otroEmisor = new EmisorTokens(
            config.codificadorJwt(llave), llave, conLlave("", "otro"), Clock.systemUTC());
        String token = otroEmisor.emitir(Fixtures.usuario("hash"), false).accessToken();
        JwtDecoder decodificador = config.decodificadorJwt(llave, propiedades, Fixtures.sinRevocaciones());

        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rechazaUnTokenVencido() throws Exception {
        PropiedadesMs01 propiedades = Fixtures.propiedades();
        RSAKey llave = config.llaveJwt(propiedades);
        Clock haceUnaHora = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        String token = new EmisorTokens(config.codificadorJwt(llave), llave, propiedades, haceUnaHora)
            .emitir(Fixtures.usuario("hash"), false).accessToken();
        JwtDecoder decodificador = config.decodificadorJwt(llave, propiedades, Fixtures.sinRevocaciones());

        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rechazaUnTokenRevocadoPorLogoutOPorVersionDeSesion() throws Exception {
        PropiedadesMs01 propiedades = Fixtures.propiedades();
        RSAKey llave = config.llaveJwt(propiedades);
        EmisorTokens emisor = new EmisorTokens(config.codificadorJwt(llave), llave, propiedades, Clock.systemUTC());
        Usuario ana = Fixtures.usuario("hash");
        String token = emisor.emitir(ana, false).accessToken();
        ListaRevocacion lista = mock(ListaRevocacion.class);
        when(lista.versionMinima(ana.getId())).thenReturn(OptionalLong.empty());
        JwtDecoder decodificador = config.decodificadorJwt(llave, propiedades, lista);
        String jti = decodificador.decode(token).getId();

        when(lista.tokenRevocado(jti)).thenReturn(true);
        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtValidationException.class);

        when(lista.tokenRevocado(jti)).thenReturn(false);
        when(lista.versionMinima(ana.getId())).thenReturn(OptionalLong.of(1));
        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtValidationException.class);

        ana.revocarSesiones();
        String nuevo = emisor.emitir(ana, false).accessToken();
        assertThat(decodificador.decode(nuevo).getSubject()).isEqualTo(ana.getId().toString());
    }

    @Test
    void siDb05NoRespondeElTokenSeRechaza() throws Exception {
        PropiedadesMs01 propiedades = Fixtures.propiedades();
        RSAKey llave = config.llaveJwt(propiedades);
        String token = new EmisorTokens(config.codificadorJwt(llave), llave, propiedades, Clock.systemUTC())
            .emitir(Fixtures.usuario("hash"), false).accessToken();
        ListaRevocacion lista = mock(ListaRevocacion.class);
        when(lista.tokenRevocado(anyString())).thenThrow(new RedisConnectionFailureException("db05 caído"));
        JwtDecoder decodificador = config.decodificadorJwt(llave, propiedades, lista);

        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void leeLaLlaveDesdeUnPemConSaltosEscapados() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        byte[] pkcs8 = generador.generateKeyPair().getPrivate().getEncoded();
        String pem = "-----BEGIN PRIVATE KEY-----\\n"
            // Así queda una llave de varias líneas guardada en un .env o en Infisical.
            + Base64.getEncoder().encodeToString(pkcs8).replaceAll("(.{64})", "$1\\\\n")
            + "\\n-----END PRIVATE KEY-----";

        RSAKey primera = config.llaveJwt(conLlave(pem, "acciones-ud-ms01"));
        RSAKey segunda = config.llaveJwt(conLlave(pem, "acciones-ud-ms01"));

        // Misma llave → mismo kid: los tokens sobreviven reinicios.
        assertThat(primera.getKeyID()).isEqualTo(segunda.getKeyID());
        assertThat(primera.isPrivate()).isTrue();
    }

    @Test
    void sinPemGeneraLlavesDistintas() {
        RSAKey a = config.llaveJwt(Fixtures.propiedades());
        RSAKey b = config.llaveJwt(Fixtures.propiedades());

        assertThat(a.getKeyID()).isNotEqualTo(b.getKeyID());
    }

    @Test
    void unPemInvalidoImpideArrancar() {
        assertThatThrownBy(() -> config.llaveJwt(conLlave("no-es-una-llave", "x")))
            .isInstanceOf(IllegalStateException.class);
    }
}
