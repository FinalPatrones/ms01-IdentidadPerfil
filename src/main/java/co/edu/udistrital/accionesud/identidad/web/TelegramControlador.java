package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio.EnlaceTelegram;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio.EstadoTelegram;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Vinculación de Telegram del usuario autenticado. El usuario sale del JWT, nunca de la URL. */
@RestController
@RequestMapping("/usuarios/me/telegram")
@SecurityRequirement(name = OpenApiConfig.JWT)
@Tag(name = OpenApiConfig.TAG_PREFERENCIAS)
public class TelegramControlador {

    private final TelegramServicio telegram;

    public TelegramControlador(TelegramServicio telegram) {
        this.telegram = telegram;
    }

    @Operation(summary = "Consultar mi vinculación con Telegram",
        description = "`activo=false` si el canal está apagado con TELEGRAM_ACTIVO.")
    @ApiResponse(responseCode = "200", description = "Estado de la vinculación")
    @GetMapping
    public EstadoTelegram estado(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return telegram.estado(UsuarioControlador.usuario(token));
    }

    @Operation(summary = "Generar el enlace para vincular Telegram",
        description = "Enlace de un solo uso al bot. La vinculación termina cuando el usuario pulsa \"Iniciar\".")
    @ApiResponse(responseCode = "201", description = "Enlace generado")
    @ApiResponse(responseCode = "404", description = "El canal está apagado")
    @PostMapping("/enlace")
    @ResponseStatus(HttpStatus.CREATED)
    public EnlaceTelegram generarEnlace(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return telegram.generarEnlace(UsuarioControlador.usuario(token));
    }

    @Operation(summary = "Desvincular Telegram",
        description = "Quita el canal de las preferencias y publica PreferenciasActualizadas (E02) si cambiaron.")
    @ApiResponse(responseCode = "204", description = "Sin vínculo")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desvincular(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        telegram.desvincular(UsuarioControlador.usuario(token));
    }
}
