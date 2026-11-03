package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Cookie del refresh token: HttpOnly (el JavaScript del frontend no la lee),
 * {@code Secure}, {@code SameSite=Strict} (no viaja en peticiones de otros sitios, lo
 * que evita el CSRF sobre {@code /auth/token/refrescar}) y limitada a la ruta de
 * autenticación ({@code /api/auth} detrás de inf01).
 */
@Component
public class CookieSesion {

    private final PropiedadesSesion propiedades;

    public CookieSesion(PropiedadesSesion propiedades) {
        this.propiedades = propiedades;
    }

    public ResponseCookie crear(String valor, Duration duracion) {
        return base(valor).maxAge(duracion).build();
    }

    /** Borra la cookie en el navegador (logout o sesión inválida). */
    public ResponseCookie borrar() {
        return base("").maxAge(Duration.ZERO).build();
    }

    /** Valor de la cookie en la petición, o {@code null}. */
    public String leer(HttpServletRequest peticion) {
        Cookie[] cookies = peticion.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (propiedades.cookieNombre().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie.ResponseCookieBuilder base(String valor) {
        return ResponseCookie.from(propiedades.cookieNombre(), valor)
            .httpOnly(true)
            .secure(propiedades.cookieSegura())
            .sameSite("Strict")
            .path(propiedades.cookieRuta());
    }
}
