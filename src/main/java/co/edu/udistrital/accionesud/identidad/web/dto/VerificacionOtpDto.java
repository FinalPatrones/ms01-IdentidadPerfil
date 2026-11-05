package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.OperacionSensible;
import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Cuerpo de {@code POST /interno/usuarios/{id}/otp/verificar}. */
public record VerificacionOtpDto(
        @NotNull OperacionSensible operacion,
        @NotBlank @Pattern(regexp = Reglas.REFERENCIA_OTP, message = Reglas.MENSAJE_REFERENCIA_OTP)
        String referencia,
        @NotBlank @Pattern(regexp = Reglas.CODIGO, message = Reglas.MENSAJE_CODIGO) String codigo) {

    /** Sin el código: así no aparece si el DTO llega a un log. */
    @Override
    public String toString() {
        return "VerificacionOtpDto[operacion=" + operacion + ", referencia=" + referencia + "]";
    }
}
