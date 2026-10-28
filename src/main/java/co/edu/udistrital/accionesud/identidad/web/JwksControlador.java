package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Llaves públicas para validar los JWT de ms01 desde cualquier servicio. */
@RestController
@Tag(name = OpenApiConfig.TAG_AUTENTICACION)
public class JwksControlador {

    private final Map<String, Object> jwksPublico;

    public JwksControlador(RSAKey llaveJwt) {
        // toPublicJWKSet descarta la parte privada.
        this.jwksPublico = new JWKSet(llaveJwt).toPublicJWKSet().toJSONObject();
    }

    @Operation(summary = "Llaves públicas (JWKS) para validar los JWT de ms01")
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return jwksPublico;
    }
}
