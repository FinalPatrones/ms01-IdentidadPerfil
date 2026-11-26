package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.servicio.ContactoServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContactoServicio.Contacto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contacto de un usuario para ms08. Solo red backend: inf01 responde 404 a {@code /interno/}. */
@RestController
@Tag(name = OpenApiConfig.TAG_INTERNO)
public class ContactoInternoControlador {

    private final ContactoServicio contactos;

    public ContactoInternoControlador(ContactoServicio contactos) {
        this.contactos = contactos;
    }

    @Operation(summary = "Contacto de un usuario (ms08)",
        description = "Nombre, correo y teléfono para enviarle los avisos por su canal preferido. "
            + "Datos personales: no registrar el cuerpo en logs.")
    @ApiResponse(responseCode = "200", description = "Contacto del usuario")
    @ApiResponse(responseCode = "404", description = "El usuario no existe")
    @GetMapping("/interno/usuarios/{id}/contacto")
    public Contacto contacto(@PathVariable UUID id) {
        return contactos.obtener(id);
    }

    @Operation(summary = "Contactos del personal interno por rol (ms08)",
        description = "Administradores, oficiales de cumplimiento o junta directiva que pueden iniciar "
            + "sesión, para avisarles anomalías y casos de fraude (AUD-312). Ejemplo: "
            + "?rol=ADMINISTRADOR&rol=OFICIAL_CUMPLIMIENTO. Datos personales: no registrar el cuerpo en logs.")
    @ApiResponse(responseCode = "200", description = "Contactos sin repetir (puede ser una lista vacía)")
    @ApiResponse(responseCode = "400", description = "Falta el rol o no es un rol válido")
    @GetMapping("/interno/usuarios/contactos")
    public List<Contacto> contactosPorRol(@RequestParam("rol") List<Rol> roles) {
        return contactos.conRoles(roles);
    }
}
