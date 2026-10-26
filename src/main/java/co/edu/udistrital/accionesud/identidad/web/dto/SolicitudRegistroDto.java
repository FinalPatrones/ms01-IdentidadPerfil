package co.edu.udistrital.accionesud.identidad.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /auth/registro}. */
public record SolicitudRegistroDto(
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotBlank @Email @Size(max = 254) String correo,
        @NotBlank
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "debe estar en formato E.164 (+573001234567)")
        String telefono,
        @NotBlank
        @Size(min = 10, max = 72, message = "debe tener entre 10 y 72 caracteres")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "debe combinar letras y números")
        String contrasena) {

    @Override
    public String toString() {
        return "SolicitudRegistroDto[correo=" + correo + "]";
    }
}
