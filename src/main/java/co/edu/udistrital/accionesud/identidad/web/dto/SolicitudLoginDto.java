package co.edu.udistrital.accionesud.identidad.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /auth/login}. */
public record SolicitudLoginDto(
        @NotBlank @Size(max = 254) String correo,
        @NotBlank @Size(max = 72) String contrasena) {

    @Override
    public String toString() {
        return "SolicitudLoginDto[correo=" + correo + "]";
    }
}
