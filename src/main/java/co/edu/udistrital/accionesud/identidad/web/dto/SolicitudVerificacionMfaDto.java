package co.edu.udistrital.accionesud.identidad.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /auth/mfa/verificar}. */
public record SolicitudVerificacionMfaDto(
        @NotBlank @Size(max = 254) String correo,
        @NotBlank @Pattern(regexp = "^\\d{6}$", message = "debe tener 6 dígitos") String codigo) {

    @Override
    public String toString() {
        return "SolicitudVerificacionMfaDto[correo=" + correo + "]";
    }
}
