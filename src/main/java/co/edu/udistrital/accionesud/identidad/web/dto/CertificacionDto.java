package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Certificación del comisionista (HU-09 CA3). */
public record CertificacionDto(
        @Schema(example = "AMV-2026-001234")
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{4,40}$", message = "debe tener de 4 a 40 letras, números o -")
        String numero,
        @Schema(example = "Autorregulador del Mercado de Valores (AMV)")
        @NotBlank @Size(min = 2, max = 120) String entidad,
        @NotNull @Future(message = "debe estar vigente") LocalDate vigenteHasta) {

    public static CertificacionDto de(CertificacionComisionista.Datos datos) {
        return datos == null ? null : new CertificacionDto(datos.numero(), datos.entidad(), datos.vigenteHasta());
    }

    public CertificacionComisionista.Datos aDatos() {
        return new CertificacionComisionista.Datos(numero, entidad, vigenteHasta);
    }
}
