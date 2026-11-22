package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContrasenaServicio;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio;
import co.edu.udistrital.accionesud.identidad.servicio.DatosRegistroInvalidosException;
import co.edu.udistrital.accionesud.identidad.servicio.IdentificacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.InteresesDto;
import co.edu.udistrital.accionesud.identidad.web.dto.NotificacionesDto;
import co.edu.udistrital.accionesud.identidad.web.dto.OperacionesDto;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaMisDatosBroker;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaUsuario;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudCambioContrasenaDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudDatosBrokerDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudEdicionPerfilDto;
import co.edu.udistrital.accionesud.identidad.web.dto.VisualizacionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Datos y preferencias del usuario autenticado (EP-03 · HU-12 a HU-15 · CU-14,
 * CU-34). Todas las rutas leen el usuario del {@code sub} del JWT, nunca de la URL.
 */
@RestController
@RequestMapping("/usuarios/me")
@SecurityRequirement(name = OpenApiConfig.JWT)
public class UsuarioControlador {

    private static final String SIN_PERFIL = "El usuario es interno y no tiene perfil bursátil";

    private final PerfilServicio perfiles;
    private final PreferenciasServicio preferencias;
    private final ContrasenaServicio contrasenas;
    private final TelegramServicio telegram;
    private final CookieSesion cookie;
    private final CorreccionDatosBrokerServicio correcciones;
    private final AvatarServicio avatares;
    private final IdentificacionServicio identificaciones;

    public UsuarioControlador(PerfilServicio perfiles, PreferenciasServicio preferencias,
            ContrasenaServicio contrasenas, TelegramServicio telegram, CookieSesion cookie,
            CorreccionDatosBrokerServicio correcciones, AvatarServicio avatares,
            IdentificacionServicio identificaciones) {
        this.perfiles = perfiles;
        this.preferencias = preferencias;
        this.contrasenas = contrasenas;
        this.telegram = telegram;
        this.cookie = cookie;
        this.correcciones = correcciones;
        this.avatares = avatares;
        this.identificaciones = identificaciones;
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Consultar mis datos",
        description = "Datos personales, roles, estado, premium, avatar (`tipo`, `color`, `url`) y "
            + "(solo inversionistas) perfil bursátil e intereses.")
    @ApiResponse(responseCode = "200", description = "Datos del usuario")
    @ApiResponse(responseCode = "401", description = "Sin token o token inválido")
    @GetMapping
    public RespuestaUsuario obtener(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        UUID id = usuario(token);
        return RespuestaUsuario.de(perfiles.obtener(id), avatares.vista(id));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Consultar mis datos del bróker",
        description = "Los datos con que se pidió la cuenta en Alpaca (documento enmascarado), el estado de la "
            + "cuenta y, si Alpaca la rechazó, el motivo y los campos a corregir (HU-08 CA3).")
    @ApiResponse(responseCode = "200", description = "Datos y estado de la cuenta")
    @ApiResponse(responseCode = "401", description = "Sin token o token inválido")
    @ApiResponse(responseCode = "409", description = SIN_PERFIL)
    @GetMapping("/datos-broker")
    public RespuestaMisDatosBroker datosBroker(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return RespuestaMisDatosBroker.de(correcciones.obtener(usuario(token)));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Corregir mis datos del bróker",
        description = "Corrige los datos que Alpaca rechazó y vuelve a pedir la cuenta: publica "
            + "DatosBrokerActualizados y la cuenta queda CORRECCION_ENVIADA hasta que ms05 informe el resultado. "
            + "Solo mientras Alpaca no haya abierto la cuenta (HU-08 CA3).")
    @ApiResponse(responseCode = "200", description = "Datos corregidos; la cuenta se vuelve a pedir")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (`errores` por campo)")
    @ApiResponse(responseCode = "401", description = "Sin token o token inválido")
    @ApiResponse(responseCode = "409",
        description = "La cuenta en Alpaca ya existe, el documento pertenece a otro usuario o es un usuario interno")
    @PutMapping("/datos-broker")
    public RespuestaMisDatosBroker corregirDatosBroker(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudDatosBrokerDto cuerpo) {
        return RespuestaMisDatosBroker.de(correcciones.corregir(usuario(token), cuerpo.aCorreccion()));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Actualizar mi perfil e identificación",
        description = "S6-36: identificación y dirección parciales; guarda historial y deja sincronización "
            + "PENDIENTE con DatosIdentificacionActualizados. No significa que Alpaca haya aplicado el cambio. "
            + "Nivel bursátil conserva PreferenciasActualizadas. Correo y teléfono no se editan aquí.")
    @ApiResponse(responseCode = "200", description = "Datos actualizados")
    @ApiResponse(responseCode = "400", description = "Nivel inválido")
    @ApiResponse(responseCode = "409", description = "Sin datos del bróker, documento ocupado o edición pendiente")
    @PatchMapping
    public RespuestaUsuario actualizar(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudEdicionPerfilDto cuerpo) {
        UUID id = usuario(token);
        Map<String, String> cambios = cuerpo.cambios();
        NivelExperiencia nivel = cuerpo.nivelExperiencia() == null
            ? null : NivelExperiencia.valueOf(cuerpo.nivelExperiencia());
        if (cambios.isEmpty()) {
            if (nivel == null) {
                throw new DatosRegistroInvalidosException(Map.of("campos", "indique al menos un campo modificable"));
            }
            return RespuestaUsuario.de(perfiles.cambiarNivel(id, nivel), avatares.vista(id));
        }
        return RespuestaUsuario.de(identificaciones.actualizar(id, cambios, nivel), avatares.vista(id));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Cambiar mi contraseña",
        description = "Exige la contraseña actual y cierra todas las sesiones, incluida esta (HU-11 CA2).")
    @ApiResponse(responseCode = "204", description = "Contraseña cambiada; iniciar sesión de nuevo")
    @ApiResponse(responseCode = "400", description = "Contraseña actual incorrecta o nueva inválida (`errores`)")
    @PutMapping("/contrasena")
    public ResponseEntity<Void> cambiarContrasena(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudCambioContrasenaDto cuerpo) {
        contrasenas.cambiar(usuario(token), cuerpo.contrasenaActual(), cuerpo.contrasenaNueva());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.borrar().toString()).build();
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Consultar mis intereses")
    @ApiResponse(responseCode = "200", description = "Mercados y sectores de interés")
    @ApiResponse(responseCode = "409", description = SIN_PERFIL)
    @GetMapping("/intereses")
    public InteresesDto intereses(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return InteresesDto.de(perfiles.intereses(usuario(token)));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Reemplazar mis intereses",
        description = "Publica PreferenciasActualizadas (E02) para que el dashboard use los nuevos (HU-13 CA1).")
    @ApiResponse(responseCode = "200", description = "Intereses guardados")
    @ApiResponse(responseCode = "400", description = "Códigos inválidos: `errores` por campo")
    @ApiResponse(responseCode = "409", description = SIN_PERFIL)
    @PutMapping("/intereses")
    public InteresesDto reemplazarIntereses(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token, @Valid @RequestBody InteresesDto cuerpo) {
        return InteresesDto.de(perfiles.reemplazarIntereses(usuario(token), cuerpo.mercados(), cuerpo.sectores()));
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Consultar mis preferencias de notificación",
        description = "Todos los eventos con sus canales; `personalizadas=false` mientras rigen las predeterminadas.")
    @ApiResponse(responseCode = "200", description = "Preferencias")
    @GetMapping("/preferencias/notificaciones")
    public NotificacionesDto notificaciones(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return segunCanales(NotificacionesDto.de(preferencias.notificaciones(usuario(token))));
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Reemplazar mis preferencias de notificación",
        description = "Los eventos que no lleguen quedan sin canales. Publica PreferenciasActualizadas (E02) y ms08 "
            + "las aplica en el siguiente envío (HU-12 CA2).")
    @ApiResponse(responseCode = "200", description = "Preferencias guardadas")
    @ApiResponse(responseCode = "400", description = "Evento o canal inválido, evento repetido o Telegram sin vincular")
    @PutMapping("/preferencias/notificaciones")
    public NotificacionesDto reemplazarNotificaciones(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody NotificacionesDto cuerpo) {
        int repetido = cuerpo.eventoRepetido();
        if (repetido >= 0) {
            throw new DatosRegistroInvalidosException(Map.of(
                "notificaciones[" + repetido + "].evento", "el evento está repetido"));
        }
        telegram.validarSeleccion(usuario(token), cuerpo.canalesElegidos());
        return segunCanales(
            NotificacionesDto.de(preferencias.reemplazarNotificaciones(usuario(token), cuerpo.aMapa())));
    }

    /** Con el canal apagado, Telegram no se muestra aunque siga guardado. */
    private NotificacionesDto segunCanales(NotificacionesDto preferenciasUsuario) {
        return telegram.disponible() ? preferenciasUsuario : preferenciasUsuario.sinTelegram();
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Consultar mis preferencias de visualización")
    @ApiResponse(responseCode = "200", description = "Preferencias (las predeterminadas si nunca se guardaron)")
    @GetMapping("/preferencias/visualizacion")
    public VisualizacionDto visualizacion(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return VisualizacionDto.de(preferencias.visualizacion(usuario(token)));
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Reemplazar mis preferencias de visualización",
        description = "umbralPesoPct es obligatorio si ocultarMenorPeso es true y debe faltar si es false (HU-15).")
    @ApiResponse(responseCode = "200", description = "Preferencias guardadas")
    @ApiResponse(responseCode = "400", description = "Valores fuera de rango o incoherentes")
    @PutMapping("/preferencias/visualizacion")
    public VisualizacionDto reemplazarVisualizacion(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody VisualizacionDto cuerpo) {
        return VisualizacionDto.de(preferencias.reemplazarVisualizacion(usuario(token), cuerpo.aValores()));
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Consultar mis preferencias de operación")
    @ApiResponse(responseCode = "200", description = "Preferencias (las predeterminadas si nunca se guardaron)")
    @GetMapping("/preferencias/operaciones")
    public OperacionesDto operaciones(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return OperacionesDto.de(preferencias.operaciones(usuario(token)));
    }

    @Operation(tags = OpenApiConfig.TAG_PREFERENCIAS, summary = "Reemplazar mis preferencias de operación",
        description = "El umbral de doble autorización es obligatorio si está activa y no puede superar el límite "
            + "diario (HU-14 CA2). ms04 las consulta por /interno.")
    @ApiResponse(responseCode = "200", description = "Preferencias guardadas")
    @ApiResponse(responseCode = "400", description = "Valores fuera de rango o incoherentes")
    @PutMapping("/preferencias/operaciones")
    public OperacionesDto reemplazarOperaciones(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody OperacionesDto cuerpo) {
        return OperacionesDto.de(preferencias.reemplazarOperaciones(usuario(token), cuerpo.aValores()));
    }

    static UUID usuario(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
