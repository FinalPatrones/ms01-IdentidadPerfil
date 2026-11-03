package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Cuerpo y respuesta de {@code /usuarios/me/intereses}; códigos de mercado y sector de ms02. */
public record InteresesDto(
        @Schema(description = "0 a 10 códigos de mercado de ms02", example = "[\"NASDAQ\", \"NYSE\"]")
        @NotNull @Size(max = 10)
        List<@NotNull @Pattern(regexp = Reglas.MERCADO, message = "código de mercado inválido") String>
            interesesMercado,
        @Schema(description = "1 a 20 códigos de sector de ms02", example = "[\"TECNOLOGIA\"]")
        @NotEmpty @Size(max = 20)
        List<@NotNull @Pattern(regexp = Reglas.SECTOR, message = "código de sector inválido") String>
            interesesSector) {

    public static InteresesDto de(Perfil perfil) {
        return new InteresesDto(List.copyOf(perfil.getInteresesMercado()), List.copyOf(perfil.getInteresesSector()));
    }

    public Set<String> mercados() {
        return new TreeSet<>(interesesMercado);
    }

    public Set<String> sectores() {
        return new TreeSet<>(interesesSector);
    }
}
