package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio.SolicitudRegistro;
import co.edu.udistrital.accionesud.identidad.web.validacion.PaisIso3;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Cuerpo de {@code POST /auth/registro}: datos personales, los que exige el bróker
 * (identificación, dirección, origen de fondos, declaraciones, acuerdo) y el
 * perfil con intereses (UI-PUB-02). Los catálogos llegan como su código.
 */
public record SolicitudRegistroDto(
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotBlank @Email @Size(max = 254) String correo,
        @NotBlank
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "debe estar en formato E.164 (+573001234567)")
        String telefono,
        @NotBlank
        @Size(min = 10, max = 72, message = "debe tener entre 10 y 72 caracteres")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "debe combinar letras y números")
        String contrasena,
        @NotNull @Valid IdentificacionDto identificacion,
        @NotNull @Valid DireccionDto direccion,
        @Schema(description = "EMPLEO, AHORROS, INVERSIONES, HERENCIA, NEGOCIO o FAMILIA")
        @NotEmpty @Size(max = 6)
        List<@NotNull @Pattern(regexp = ORIGENES, message = "debe ser uno de: " + ORIGENES) String> origenFondos,
        @NotNull @Valid DeclaracionesDto declaraciones,
        @NotNull @Valid PerfilDto perfil,
        @Schema(description = "Acuerdo de cliente del bróker; versión, fecha e IP las pone el servidor")
        @NotNull @AssertTrue(message = "debe aceptar el acuerdo de cliente del bróker") Boolean aceptaAcuerdoCliente,
              @Schema(
                description = "Autorización de tratamiento de datos personales; versión, fecha e IP las pone el servidor"
        )
        @NotNull
        @AssertTrue(
                message = "debe autorizar el tratamiento de sus datos personales"
        )
        Boolean autorizaTratamientoDatos) {
    static final String TIPOS_DOCUMENTO = "CC|CE|PASAPORTE";
    static final String ORIGENES = "EMPLEO|AHORROS|INVERSIONES|HERENCIA|NEGOCIO|FAMILIA";
    static final String NIVELES = "PRINCIPIANTE|INTERMEDIO|AVANZADO";

    public SolicitudRegistro aSolicitud() {
        Set<OrigenFondos> origenes = EnumSet.noneOf(OrigenFondos.class);
        origenFondos.forEach(o -> origenes.add(OrigenFondos.valueOf(o)));
        return new SolicitudRegistro(
            nombre, apellido, correo, telefono, contrasena,
            new DatosBroker.Identificacion(
                TipoDocumento.valueOf(identificacion.tipoDocumento()), identificacion.numeroDocumento(),
                identificacion.fechaNacimiento(), identificacion.paisCiudadania(), identificacion.paisNacimiento(),
                identificacion.paisResidenciaFiscal()),
            new DatosBroker.Direccion(
                direccion.linea(), direccion.ciudad(), direccion.departamento(), direccion.codigoPostal(),
                direccion.pais()),
            new DatosBroker.Declaraciones(
                declaraciones.personaControl(), declaraciones.afiliadoBolsaFinra(),
                declaraciones.politicamenteExpuesto(), declaraciones.familiarExpuesto()),
            origenes, NivelExperiencia.valueOf(perfil.nivelExperiencia()),
            new TreeSet<>(perfil.interesesMercado() == null ? List.of() : perfil.interesesMercado()),
            new TreeSet<>(perfil.interesesSector()));
    }

    @Override
    public String toString() {
        return "SolicitudRegistroDto[correo=" + correo + "]";
    }

    /** Identificación; los países en ISO 3166-1 alfa-3. */
    public record IdentificacionDto(
            @Schema(allowableValues = {"CC", "CE", "PASAPORTE"})
            @NotBlank @Pattern(regexp = TIPOS_DOCUMENTO, message = "debe ser uno de: " + TIPOS_DOCUMENTO)
            String tipoDocumento,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{4,20}$", message = "debe tener de 4 a 20 letras, números o -")
            String numeroDocumento,
            @NotNull @Past LocalDate fechaNacimiento,
            @Schema(description = "ISO 3166-1 alfa-3", example = "COL")
            @NotBlank @PaisIso3 String paisCiudadania,
            @Schema(description = "ISO 3166-1 alfa-3", example = "COL")
            @NotBlank @PaisIso3 String paisNacimiento,
            @Schema(description = "ISO 3166-1 alfa-3", example = "COL")
            @NotBlank @PaisIso3 String paisResidenciaFiscal) {

        @Override
        public String toString() {
            return "IdentificacionDto[tipoDocumento=" + tipoDocumento + "]";
        }
    }

    /** Dirección de residencia. */
    public record DireccionDto(
            @NotBlank @Size(max = 120) String linea,
            @NotBlank @Size(max = 80) String ciudad,
            @NotBlank @Size(max = 80) String departamento,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9 -]{3,12}$", message = "debe tener de 3 a 12 caracteres")
            String codigoPostal,
            @Schema(description = "ISO 3166-1 alfa-3", example = "COL") @NotBlank @PaisIso3 String pais) {

        @Override
        public String toString() {
            return "DireccionDto[pais=" + pais + "]";
        }
    }

    /** Las cuatro declaraciones son obligatorias: {@code null} no cuenta como "no". */
    public record DeclaracionesDto(
            @NotNull Boolean personaControl,
            @NotNull Boolean afiliadoBolsaFinra,
            @NotNull Boolean politicamenteExpuesto,
            @NotNull Boolean familiarExpuesto) {
    }

    /** Nivel e intereses; los códigos de mercado y sector son los de ms02. */
    public record PerfilDto(
            @Schema(allowableValues = {"PRINCIPIANTE", "INTERMEDIO", "AVANZADO"})
            @NotBlank @Pattern(regexp = NIVELES, message = "debe ser uno de: " + NIVELES) String nivelExperiencia,
            @Size(max = 10)
            List<@NotNull @Pattern(regexp = "^[A-Z][A-Z0-9]{1,9}$", message = "código de mercado inválido") String>
                interesesMercado,
            @NotEmpty @Size(max = 20)
            List<@NotNull @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,29}$", message = "código de sector inválido") String>
                interesesSector) {
    }
}
