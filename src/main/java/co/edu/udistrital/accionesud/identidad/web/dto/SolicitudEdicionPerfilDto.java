package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.web.validacion.PaisIso3;
import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/** PATCH parcial: ausente o null conserva el valor. Ningún dato obligatorio se puede borrar. */
public record SolicitudEdicionPerfilDto(
        @Pattern(regexp = Reglas.NIVELES) String nivelExperiencia,
        @Size(max = 80) @Pattern(regexp = TEXTO) String nombre,
        @Size(max = 80) @Pattern(regexp = TEXTO) String apellido,
        @Valid IdentificacionDto identificacion,
        @Valid DireccionDto direccion) {

    private static final String TEXTO = "(?s).*\\S.*";

    public Map<String, String> cambios() {
        Map<String, String> cambios = new TreeMap<>();
        agregar(cambios, "nombre", nombre);
        agregar(cambios, "apellido", apellido);
        if (identificacion != null) {
            identificacion.agregarA(cambios);
        }
        if (direccion != null) {
            direccion.agregarA(cambios);
        }
        return cambios;
    }

    private static void agregar(Map<String, String> cambios, String campo, Object valor) {
        if (valor != null) {
            cambios.put(campo, valor.toString().trim());
        }
    }

    @Override
    public String toString() {
        return "SolicitudEdicionPerfilDto[***]";
    }

    public record IdentificacionDto(
            @Pattern(regexp = "CC|CE|PASAPORTE") String tipoDocumento,
            @Pattern(regexp = "^[A-Za-z0-9-]{4,20}$") String numeroDocumento,
            @Past LocalDate fechaNacimiento,
            @PaisIso3 String paisCiudadania,
            @PaisIso3 String paisNacimiento,
            @PaisIso3 String paisResidenciaFiscal) {

        void agregarA(Map<String, String> cambios) {
            agregar(cambios, "identificacion.tipoDocumento", tipoDocumento);
            agregar(cambios, "identificacion.numeroDocumento", numeroDocumento);
            agregar(cambios, "identificacion.fechaNacimiento", fechaNacimiento);
            agregar(cambios, "identificacion.paisCiudadania", paisCiudadania);
            agregar(cambios, "identificacion.paisNacimiento", paisNacimiento);
            agregar(cambios, "identificacion.paisResidenciaFiscal", paisResidenciaFiscal);
        }

        @Override
        public String toString() {
            return "IdentificacionDto[***]";
        }
    }

    public record DireccionDto(
            @Size(max = 120) @Pattern(regexp = TEXTO) String linea,
            @Size(max = 80) @Pattern(regexp = TEXTO) String ciudad,
            @Size(max = 80) @Pattern(regexp = TEXTO) String departamento,
            @Pattern(regexp = "^[A-Za-z0-9 -]{3,12}$") String codigoPostal,
            @PaisIso3 String pais) {

        void agregarA(Map<String, String> cambios) {
            agregar(cambios, "direccion.linea", linea);
            agregar(cambios, "direccion.ciudad", ciudad);
            agregar(cambios, "direccion.departamento", departamento);
            agregar(cambios, "direccion.codigoPostal", codigoPostal);
            agregar(cambios, "direccion.pais", pais);
        }

        @Override
        public String toString() {
            return "DireccionDto[***]";
        }
    }
}
