package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.OrdenPortafolio;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaVisualizacion;
import co.edu.udistrital.accionesud.identidad.dominio.TipoVista;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/** Preferencias de visualización del portafolio (HU-15). */
public record VisualizacionDto(
        @Schema(allowableValues = {"GRAFICO", "LISTA"})
        @NotBlank @Pattern(regexp = "GRAFICO|LISTA", message = "debe ser GRAFICO o LISTA") String tipoVista,
        @Schema(allowableValues = {"PESO", "NOMBRE", "RENDIMIENTO", "VALOR"})
        @NotBlank
        @Pattern(regexp = "PESO|NOMBRE|RENDIMIENTO|VALOR", message = "debe ser PESO, NOMBRE, RENDIMIENTO o VALOR")
        String orden,
        @NotNull Boolean ocultarMenorPeso,
        @Schema(description = "Porcentaje (0.1 a 50) bajo el que se ocultan los activos; solo si ocultarMenorPeso",
            example = "2.5")
        @DecimalMin(value = "0.1", message = "debe ser al menos 0.1")
        @DecimalMax(value = "50", message = "no puede superar 50")
        @Digits(integer = 2, fraction = 2, message = "admite hasta 2 decimales")
        BigDecimal umbralPesoPct) {

    public static VisualizacionDto de(PreferenciaVisualizacion.Valores valores) {
        return new VisualizacionDto(valores.tipoVista().name(), valores.orden().name(), valores.ocultarMenorPeso(),
            valores.umbralPesoPct());
    }

    public PreferenciaVisualizacion.Valores aValores() {
        return new PreferenciaVisualizacion.Valores(
            TipoVista.valueOf(tipoVista), OrdenPortafolio.valueOf(orden), ocultarMenorPeso, umbralPesoPct);
    }
}
