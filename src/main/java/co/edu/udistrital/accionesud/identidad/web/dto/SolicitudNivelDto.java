package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Cuerpo de {@code PATCH /usuarios/me}: por ahora solo el nivel bursátil declarado. */
public record SolicitudNivelDto(
        @Schema(allowableValues = {"PRINCIPIANTE", "INTERMEDIO", "AVANZADO"})
        @NotBlank @Pattern(regexp = Reglas.NIVELES, message = "debe ser uno de: " + Reglas.NIVELES)
        String nivelExperiencia) {
}
