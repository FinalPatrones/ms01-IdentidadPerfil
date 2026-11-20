package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/**
 * Cuerpo de {@code PATCH /admin/usuarios/{id}/roles}: el conjunto completo de roles.
 * Al menos uno. INVERSIONISTA se puede quitar y solo vuelve a quien se registró como inversionista.
 */
public record SolicitudRolesDto(
        @NotEmpty @Size(max = 5)
        List<@NotNull @Pattern(regexp = ROLES, message = "debe ser uno de: " + ROLES) String> roles,
        @Schema(description = "Obligatoria al dar COMISIONISTA si aún no tiene una registrada")
        @Valid CertificacionDto certificacion) {

    static final String ROLES = "INVERSIONISTA|COMISIONISTA|ADMINISTRADOR|OFICIAL_CUMPLIMIENTO|JUNTA_DIRECTIVA";

    public Set<Rol> aRoles() {
        return SolicitudUsuarioInternoDto.roles(roles);
    }
}
