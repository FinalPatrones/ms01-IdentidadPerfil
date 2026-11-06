package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.VinculoTelegramDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Telegram entre servicios. Solo red backend: inf01 responde 404 a {@code /interno/}. */
@RestController
@Tag(name = OpenApiConfig.TAG_INTERNO)
public class TelegramInternoControlador {

    private final TelegramServicio telegram;

    public TelegramInternoControlador(TelegramServicio telegram) {
        this.telegram = telegram;
    }

    @Operation(summary = "Completa la vinculación de Telegram (bot de ms08)",
        description = "Consume el token de un solo uso del enlace y guarda el chat del usuario.")
    @ApiResponse(responseCode = "204", description = "Cuenta vinculada")
    @ApiResponse(responseCode = "400", description = "Token o chat con formato inválido")
    @ApiResponse(responseCode = "404", description = "Token inválido, usado o vencido, o canal apagado")
    @ApiResponse(responseCode = "409", description = "Esa cuenta de Telegram ya está vinculada a otro usuario")
    @PostMapping("/interno/telegram/vinculos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void vincular(@Valid @RequestBody VinculoTelegramDto cuerpo) {
        telegram.vincular(cuerpo.token(), cuerpo.chatId());
    }

    @Operation(summary = "Chat de Telegram de un usuario (ms08)",
        description = "Destino para notificarlo por Telegram. Es un dato personal: no registrarlo en logs.")
    @ApiResponse(responseCode = "200", description = "Chat del usuario")
    @ApiResponse(responseCode = "404", description = "Sin Telegram vinculado o canal apagado")
    @GetMapping("/interno/usuarios/{id}/telegram")
    public Map<String, String> chat(@PathVariable UUID id) {
        return Map.of("chatId", telegram.chatDe(id));
    }
}
