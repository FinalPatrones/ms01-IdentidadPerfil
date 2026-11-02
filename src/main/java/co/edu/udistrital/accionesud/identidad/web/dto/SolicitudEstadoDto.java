package co.edu.udistrital.accionesud.identidad.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code PATCH /admin/usuarios/{id}/estado}; el motivo queda en E03 y en la auditoría. */
public record SolicitudEstadoDto(
        @Schema(allowableValues = {"ACTIVO", "INACTIVO", "OPERACIONES_RESTRINGIDAS"})
        @NotBlank
        @Pattern(regexp = "ACTIVO|INACTIVO|OPERACIONES_RESTRINGIDAS",
            message = "debe ser ACTIVO, INACTIVO u OPERACIONES_RESTRINGIDAS")
        String estado,
        @Schema(example = "Retiro de la firma comisionista")
        @NotBlank @Size(min = 5, max = 300) String motivo) {
}
