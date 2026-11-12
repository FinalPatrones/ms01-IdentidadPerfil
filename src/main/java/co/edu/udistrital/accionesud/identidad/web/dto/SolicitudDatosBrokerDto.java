package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio.Correccion;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRegistroDto.DireccionDto;
import co.edu.udistrital.accionesud.identidad.web.validacion.PaisIso3;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Cuerpo de {@code PUT /usuarios/me/datos-broker}: los datos que Alpaca puede objetar.
 * Mismas validaciones que el registro; el número de documento es opcional (vacío = no cambia).
 */
@Schema(example = """
    { "nombre": "Ana", "apellido": "Pérez",
      "identificacion": { "tipoDocumento": "CC", "numeroDocumento": "",
        "fechaNacimiento": "1990-01-15", "paisCiudadania": "COL", "paisNacimiento": "COL",
        "paisResidenciaFiscal": "COL" },
      "direccion": { "linea": "Calle 1 # 2-3", "ciudad": "Bogota", "departamento": "Cundinamarca",
        "codigoPostal": "110111", "pais": "COL" } }""")
public record SolicitudDatosBrokerDto(
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotNull @Valid IdentificacionDto identificacion,
        @NotNull @Valid DireccionDto direccion) {

    public Correccion aCorreccion() {
        return new Correccion(nombre, apellido,
            new DatosBroker.Identificacion(
                TipoDocumento.valueOf(identificacion.tipoDocumento()), identificacion.numeroDocumento(),
                identificacion.fechaNacimiento(), identificacion.paisCiudadania(), identificacion.paisNacimiento(),
                identificacion.paisResidenciaFiscal()),
            new DatosBroker.Direccion(
                direccion.linea(), direccion.ciudad(), direccion.departamento(), direccion.codigoPostal(),
                direccion.pais()));
    }

    @Override
    public String toString() {
        return "SolicitudDatosBrokerDto[***]";
    }

    /** Identificación; {@code numeroDocumento} vacío conserva el actual. */
    public record IdentificacionDto(
            @Schema(allowableValues = {"CC", "CE", "PASAPORTE"})
            @NotBlank
            @Pattern(regexp = SolicitudRegistroDto.TIPOS_DOCUMENTO,
                message = "debe ser uno de: " + SolicitudRegistroDto.TIPOS_DOCUMENTO)
            String tipoDocumento,
            @Schema(description = "Vacío o ausente si no cambia")
            @Pattern(regexp = "^([A-Za-z0-9-]{4,20})?$", message = "debe tener de 4 a 20 letras, números o -")
            String numeroDocumento,
            @NotNull @Past LocalDate fechaNacimiento,
            @Schema(example = "COL") @NotBlank @PaisIso3 String paisCiudadania,
            @Schema(example = "COL") @NotBlank @PaisIso3 String paisNacimiento,
            @Schema(example = "COL") @NotBlank @PaisIso3 String paisResidenciaFiscal) {

        @Override
        public String toString() {
            return "IdentificacionDto[tipoDocumento=" + tipoDocumento + "]";
        }
    }
}
