package co.edu.udistrital.accionesud.identidad.web;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Llaves públicas para validar los JWT de ms01 desde cualquier servicio. */
@RestController
public class JwksControlador {

    private final Map<String, Object> jwksPublico;

    public JwksControlador(RSAKey llaveJwt) {
        // toPublicJWKSet descarta la parte privada.
        this.jwksPublico = new JWKSet(llaveJwt).toPublicJWKSet().toJSONObject();
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return jwksPublico;
    }
}
