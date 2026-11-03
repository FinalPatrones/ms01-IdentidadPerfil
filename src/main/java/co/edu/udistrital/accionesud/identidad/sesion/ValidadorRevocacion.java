package co.edu.udistrital.accionesud.identidad.sesion;

import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import java.util.OptionalLong;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Rechaza los tokens revocados (logout) o de una versión de sesión vieja (cambio
 * de contraseña, de rol o de estado). Corre en cada petición con JWT, incluida la
 * subpetición {@code auth_request} de inf01 (HU-11 CA3). Si db05 no responde se
 * rechaza el token: es preferible pedir otro login a dejar pasar uno revocado.
 */
public class ValidadorRevocacion implements OAuth2TokenValidator<Jwt> {

    private static final Logger LOG = LoggerFactory.getLogger(ValidadorRevocacion.class);
    private static final OAuth2TokenValidatorResult REVOCADO = OAuth2TokenValidatorResult.failure(
        new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "El token fue revocado", null));

    private final ListaRevocacion lista;

    public ValidadorRevocacion(ListaRevocacion lista) {
        this.lista = lista;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        try {
            if (token.getId() != null && lista.tokenRevocado(token.getId())) {
                return REVOCADO;
            }
            OptionalLong minima = lista.versionMinima(UUID.fromString(token.getSubject()));
            if (minima.isPresent() && versionDe(token) < minima.getAsLong()) {
                return REVOCADO;
            }
            return OAuth2TokenValidatorResult.success();
        } catch (DataAccessException | IllegalArgumentException e) {
            LOG.warn("No se pudo consultar la revocación del token: {}", e.getMessage());
            return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                OAuth2ErrorCodes.INVALID_TOKEN, "No se pudo verificar la revocación del token", null));
        }
    }

    static long versionDe(Jwt token) {
        Object valor = token.getClaims().get(EmisorTokens.CLAIM_VERSION_SESION);
        return valor instanceof Number numero ? numero.longValue() : 0L;
    }
}
