package co.edu.udistrital.accionesud.identidad.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Lo que entrega el bot de ms08 cuando el usuario abre el enlace de vinculación. */
public record VinculoTelegramDto(
        @Schema(example = "q1w2e3r4t5y6u7i8o9p0a1s2d3f4g5h6")
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{16,64}", message = "token inválido") String token,
        @Schema(example = "987654321")
        @NotNull @Pattern(regexp = "[1-9][0-9]{0,19}", message = "chat inválido") String chatId) {
}
