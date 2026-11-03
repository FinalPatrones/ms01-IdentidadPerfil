package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import co.edu.udistrital.accionesud.identidad.dominio.TipoOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/** Preferencias de operación (HU-14); montos en USD con hasta 2 decimales. */
public record OperacionesDto(
        @Schema(allowableValues = {"MERCADO", "LIMITE", "STOP", "STOP_LIMITE"})
        @NotBlank
        @Pattern(regexp = "MERCADO|LIMITE|STOP|STOP_LIMITE", message = "debe ser MERCADO, LIMITE, STOP o STOP_LIMITE")
        String tipoOrdenDefecto,
        @Schema(description = "Tope de compras del día; null = sin límite", example = "5000.00")
        @DecimalMin(value = "1.00", message = "debe ser al menos 1.00")
        @DecimalMax(value = "1000000.00", message = "no puede superar 1000000.00")
        @Digits(integer = 7, fraction = 2, message = "admite hasta 2 decimales")
        BigDecimal limiteDiarioUsd,
        @NotNull Boolean dobleAutorizacion,
        @Schema(description = "Monto desde el que una orden pide doble autorización; solo si dobleAutorizacion",
            example = "1000.00")
        @DecimalMin(value = "1.00", message = "debe ser al menos 1.00")
        @DecimalMax(value = "1000000.00", message = "no puede superar 1000000.00")
        @Digits(integer = 7, fraction = 2, message = "admite hasta 2 decimales")
        BigDecimal umbralDobleAutUsd) {

    public static OperacionesDto de(PreferenciaOperacion.Valores valores) {
        return new OperacionesDto(valores.tipoOrdenDefecto().name(), valores.limiteDiarioUsd(),
            valores.dobleAutorizacion(), valores.umbralDobleAutUsd());
    }

    public PreferenciaOperacion.Valores aValores() {
        return new PreferenciaOperacion.Valores(
            TipoOrden.valueOf(tipoOrdenDefecto), limiteDiarioUsd, dobleAutorizacion, umbralDobleAutUsd);
    }
}
