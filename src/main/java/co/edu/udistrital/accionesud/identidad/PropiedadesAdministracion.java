package co.edu.udistrital.accionesud.identidad;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Primer administrador (prefijo {@code ms01.admin-inicial}). Si no hay ningún
 * administrador y {@code correo} tiene valor, se crea al arrancar; define su
 * contraseña con la recuperación ({@code POST /auth/contrasena/recuperar}).
 */
@ConfigurationProperties("ms01.admin-inicial")
public record PropiedadesAdministracion(String correo, String telefono, String nombre, String apellido) {

    public boolean configurado() {
        return correo != null && !correo.isBlank();
    }
}
