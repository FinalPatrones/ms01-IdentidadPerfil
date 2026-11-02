package co.edu.udistrital.accionesud.identidad.jwt;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import com.nimbusds.jose.jwk.RSAKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Emite el access token RS256 con el usuario, su nombre, sus roles, su estado, si
 * es premium (proyección de ms11) y la versión de sesión ({@code sv}).
 */
@Component
public class EmisorTokens {

    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_ESTADO = "estado";
    public static final String CLAIM_NOMBRE = "nombre";
    public static final String CLAIM_PREMIUM = "premium";
    /** Versión de sesión: si es menor que la vigente en db05, el token está revocado. */
    public static final String CLAIM_VERSION_SESION = "sv";

    private final JwtEncoder codificador;
    private final String idLlave;
    private final String emisor;
    private final Duration duracion;
    private final Clock reloj;

    public EmisorTokens(JwtEncoder codificador, RSAKey llaveJwt, PropiedadesMs01 propiedades, Clock reloj) {
        this.codificador = codificador;
        this.idLlave = llaveJwt.getKeyID();
        this.emisor = propiedades.jwt().emisor();
        this.duracion = propiedades.jwt().duracion();
        this.reloj = reloj;
    }

    public TokenAcceso emitir(Usuario usuario, boolean premium) {
        Instant ahora = reloj.instant();
        List<String> roles = usuario.getRoles().stream().map(Rol::name).sorted().toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(emisor)
            .subject(usuario.getId().toString())
            .id(UUID.randomUUID().toString())
            .issuedAt(ahora)
            .expiresAt(ahora.plus(duracion))
            .claim(CLAIM_ROLES, roles)
            .claim(CLAIM_ESTADO, usuario.getEstado().name())
            // Para mostrar en la barra superior sin pedir el perfil completo.
            .claim(CLAIM_NOMBRE, usuario.getNombre() + " " + usuario.getApellido())
            .claim(CLAIM_PREMIUM, premium)
            .claim(CLAIM_VERSION_SESION, usuario.getVersionSesion())
            .build();
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).keyId(idLlave).type("JWT").build();
        String token = codificador.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        return new TokenAcceso(token, "Bearer", duracion.toSeconds());
    }

    public Duration getDuracion() {
        return duracion;
    }

    /** Respuesta de {@code POST /auth/mfa/verificar} y {@code POST /auth/token/refrescar}. */
    public record TokenAcceso(String accessToken, String tokenType, long expiraEn) {
    }
}
