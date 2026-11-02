package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio.SolicitudInterno;
import co.edu.udistrital.accionesud.identidad.web.validacion.Reglas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Cuerpo de {@code POST /admin/usuarios}: usuario interno (sin contraseña: la define al recuperar). */
public record SolicitudUsuarioInternoDto(
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotBlank @Email @Size(max = 254) String correo,
        @NotBlank @Pattern(regexp = Reglas.TELEFONO, message = Reglas.MENSAJE_TELEFONO) String telefono,
        @Schema(description = "COMISIONISTA, ADMINISTRADOR, OFICIAL_CUMPLIMIENTO o JUNTA_DIRECTIVA")
        @NotEmpty @Size(max = 4)
        List<@NotNull @Pattern(regexp = ROLES, message = "debe ser uno de: " + ROLES) String> roles,
        @Schema(description = "Obligatoria si roles incluye COMISIONISTA") @Valid CertificacionDto certificacion) {

    static final String ROLES = "COMISIONISTA|ADMINISTRADOR|OFICIAL_CUMPLIMIENTO|JUNTA_DIRECTIVA";

    public SolicitudInterno aSolicitud() {
        return new SolicitudInterno(nombre.trim(), apellido.trim(), correo, telefono, roles(roles),
            certificacion == null ? null : certificacion.aDatos());
    }

    static Set<Rol> roles(List<String> codigos) {
        Set<Rol> roles = EnumSet.noneOf(Rol.class);
        codigos.forEach(c -> roles.add(Rol.valueOf(c)));
        return roles;
    }

    @Override
    public String toString() {
        return "SolicitudUsuarioInternoDto[correo=" + correo + "]";
    }
}
