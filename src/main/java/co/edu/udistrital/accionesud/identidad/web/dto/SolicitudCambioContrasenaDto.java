package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code PUT /usuarios/me/contrasena}. */
public record SolicitudCambioContrasenaDto(
        @NotBlank @Size(max = Reglas.CONTRASENA_MAXIMO) String contrasenaActual,
        @NotBlank
        @Size(min = Reglas.CONTRASENA_MINIMO, max = Reglas.CONTRASENA_MAXIMO, message = Reglas.MENSAJE_LARGO_CONTRASENA)
        @Pattern(regexp = Reglas.CONTRASENA, message = Reglas.MENSAJE_CONTRASENA)
        String contrasenaNueva) {

    @Override
    public String toString() {
        return "SolicitudCambioContrasenaDto[***]";
    }
}
