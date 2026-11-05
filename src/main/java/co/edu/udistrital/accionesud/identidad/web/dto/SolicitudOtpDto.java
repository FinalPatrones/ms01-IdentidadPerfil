package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.OperacionSensible;
import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Cuerpo de {@code POST /interno/usuarios/{id}/otp}. La referencia la arma el servicio
 * que pide el código (ms06: {@code USD:150.00}) y debe repetirse igual al verificar.
 */
public record SolicitudOtpDto(
        @NotNull OperacionSensible operacion,
        @NotBlank @Pattern(regexp = Reglas.REFERENCIA_OTP, message = Reglas.MENSAJE_REFERENCIA_OTP)
        String referencia) {
}
