package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ExencionMfaServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.PaginaUsuarios;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaUsuarioAdmin;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudEstadoDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudMfaDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRolesDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudUsuarioInternoDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administración de usuarios (S3-09 · HU-09 · RF-40 · CU-26). Solo el rol
 * ADMINISTRADOR (SeguridadConfig); el intento de otro rol responde 403 y queda en el
 * log de auditoría (HU-09 CA2).
 */
@RestController
@RequestMapping("/admin/usuarios")
@Tag(name = OpenApiConfig.TAG_ADMINISTRACION)
@SecurityRequirement(name = OpenApiConfig.JWT)
public class AdminUsuariosControlador {

    private final AdministracionServicio servicio;
    private final ExencionMfaServicio exencion;

    public AdminUsuariosControlador(AdministracionServicio servicio, ExencionMfaServicio exencion) {
        this.servicio = servicio;
        this.exencion = exencion;
    }

    @Operation(summary = "Listar usuarios", description = "Filtros opcionales por rol, estado y texto (correo o "
        + "nombre); del más reciente al más antiguo.")
    @ApiResponse(responseCode = "200", description = "Página de usuarios")
    @ApiResponse(responseCode = "400", description = "Filtro o paginación inválidos")
    @ApiResponse(responseCode = "403", description = "No es administrador")
    @GetMapping
    public PaginaUsuarios listar(
            @RequestParam(required = false) Rol rol,
            @RequestParam(required = false) EstadoUsuario estado,
            @RequestParam(required = false) @Size(max = 100) String texto,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamano) {
        return PaginaUsuarios.de(servicio.listar(rol, estado, texto, pagina, tamano));
    }

    @Operation(summary = "Consultar un usuario")
    @ApiResponse(responseCode = "200", description = "Usuario con su certificación, si es comisionista")
    @ApiResponse(responseCode = "404", description = "No existe")
    @GetMapping("/{id}")
    public RespuestaUsuarioAdmin detalle(@PathVariable UUID id) {
        return RespuestaUsuarioAdmin.de(servicio.detalle(id));
    }

    @Operation(summary = "Crear un usuario interno",
        description = "Nace ACTIVO sin contraseña conocida: la define con POST /auth/contrasena/recuperar. "
            + "COMISIONISTA exige certificación (HU-09 CA3).")
    @ApiResponse(responseCode = "201", description = "Usuario creado")
    @ApiResponse(responseCode = "400", description = "Datos inválidos o comisionista sin certificación")
    @ApiResponse(responseCode = "409", description = "Correo ya registrado")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaUsuarioAdmin crear(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudUsuarioInternoDto cuerpo) {
        return RespuestaUsuarioAdmin.de(servicio.crear(cuerpo.aSolicitud(), UsuarioControlador.usuario(token)));
    }

    @Operation(summary = "Reemplazar los roles",
        description = "El cambio se refleja en el siguiente token (HU-09 CA1): los access tokens vigentes del "
            + "usuario se revocan. Debe quedar al menos un rol. INVERSIONISTA se puede quitar y solo se vuelve a "
            + "asignar a quien se registró como inversionista; no se puede quitar el rol al último administrador "
            + "habilitado ni a uno mismo.")
    @ApiResponse(responseCode = "200", description = "Roles actualizados")
    @ApiResponse(responseCode = "400", description = "Roles inválidos o comisionista sin certificación")
    @ApiResponse(responseCode = "404", description = "No existe")
    @ApiResponse(responseCode = "409", description = "Último administrador, uno mismo o cuenta sin verificar")
    @PatchMapping("/{id}/roles")
    public RespuestaUsuarioAdmin cambiarRoles(
            @PathVariable UUID id, @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudRolesDto cuerpo) {
        return RespuestaUsuarioAdmin.de(servicio.cambiarRoles(id, cuerpo.aRoles(),
            cuerpo.certificacion() == null ? null : cuerpo.certificacion().aDatos(),
            UsuarioControlador.usuario(token)));
    }

    @Operation(summary = "Cambiar el estado",
        description = "ACTIVO, INACTIVO u OPERACIONES_RESTRINGIDAS. Publica UsuarioEstadoCambiado (E03) y revoca los "
            + "tokens; INACTIVO además cierra los refresh tokens. No se desactiva al último administrador ni a uno "
            + "mismo (HU-09 CA3).")
    @ApiResponse(responseCode = "200", description = "Estado actualizado")
    @ApiResponse(responseCode = "400", description = "Estado o motivo inválido")
    @ApiResponse(responseCode = "404", description = "No existe")
    @ApiResponse(responseCode = "409", description = "Último administrador, uno mismo o cuenta sin verificar")
    @PatchMapping("/{id}/estado")
    public RespuestaUsuarioAdmin cambiarEstado(
            @PathVariable UUID id, @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudEstadoDto cuerpo) {
        return RespuestaUsuarioAdmin.de(servicio.cambiarEstado(
            id, EstadoUsuario.valueOf(cuerpo.estado()), cuerpo.motivo(), UsuarioControlador.usuario(token)));
    }

    @Operation(summary = "Apagar o exigir la verificación en dos pasos (usuarios de prueba)",
        description = "exigido=false: el login entrega la sesión sin código, los depósitos y retiros no piden "
            + "código y, si la cuenta llenó el registro sin confirmar el código, se activa (publica "
            + "UsuarioRegistrado). exigido=true: vuelve a pedir el código y cierra todas las sesiones del "
            + "usuario. Nadie cambia la suya propia.")
    @ApiResponse(responseCode = "200", description = "Usuario con su `mfaExento` actualizado")
    @ApiResponse(responseCode = "400", description = "Falta `exigido`")
    @ApiResponse(responseCode = "404", description = "No existe")
    @ApiResponse(responseCode = "409", description = "Es el propio administrador")
    @PatchMapping("/{id}/mfa")
    public RespuestaUsuarioAdmin cambiarMfa(
            @PathVariable UUID id, @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudMfaDto cuerpo) {
        return RespuestaUsuarioAdmin.de(exencion.cambiar(id, cuerpo.exigido(), UsuarioControlador.usuario(token)));
    }
}
