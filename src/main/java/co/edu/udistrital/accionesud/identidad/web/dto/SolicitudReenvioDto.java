package co.edu.udistrital.accionesud.identidad.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /auth/registro/reenviar}. */
public record SolicitudReenvioDto(@NotBlank @Size(max = 254) String correo) {
}
