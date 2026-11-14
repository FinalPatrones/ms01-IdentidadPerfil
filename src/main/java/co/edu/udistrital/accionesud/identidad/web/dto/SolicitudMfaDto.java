package co.edu.udistrital.accionesud.identidad.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de {@code PATCH /admin/usuarios/{id}/mfa}: {@code false} apaga la verificación en
 * dos pasos (usuario de prueba), {@code true} la vuelve a exigir.
 */
public record SolicitudMfaDto(
        @Schema(example = "false", description = "false: sin código en el login ni en depósitos y retiros")
        @NotNull Boolean exigido) {
}
