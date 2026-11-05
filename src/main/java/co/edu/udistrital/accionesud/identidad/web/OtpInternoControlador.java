package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.OtpOperacionServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudOtpDto;
import co.edu.udistrital.accionesud.identidad.web.dto.VerificacionOtpDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Código de un solo uso para operaciones sensibles (S4-02c). Solo red backend: lo
 * piden y lo validan ms06 (depósitos y retiros) y, más adelante, otros servicios.
 */
@RestController
@RequestMapping("/interno/usuarios/{id}/otp")
@Tag(name = OpenApiConfig.TAG_INTERNO)
public class OtpInternoControlador {

    private final OtpOperacionServicio servicio;

    public OtpInternoControlador(OtpOperacionServicio servicio) {
        this.servicio = servicio;
    }

    @Operation(summary = "Envía un código para una operación sensible (ms06)",
        description = "Genera un código de 6 dígitos atado a la operación y a la referencia, lo guarda como "
            + "HMAC con TTL en db05 y lo envía por ms08 al canal del MFA. Reemplaza el anterior de la misma "
            + "operación. 60 s entre envíos.")
    @ApiResponse(responseCode = "202", description = "Código enviado; destino enmascarado")
    @ApiResponse(responseCode = "400", description = "Operación o referencia inválida")
    @ApiResponse(responseCode = "403", description = "La cuenta no está ACTIVO")
    @ApiResponse(responseCode = "404", description = "El usuario no existe")
    @ApiResponse(responseCode = "429", description = "Antes de 60 s (Retry-After) o envíos agotados en la ventana")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DesafioMfa solicitar(@PathVariable UUID id, @Valid @RequestBody SolicitudOtpDto solicitud) {
        return servicio.solicitar(id, solicitud.operacion(), solicitud.referencia());
    }

    @Operation(summary = "Valida y consume el código de una operación (ms06)",
        description = "La operación y la referencia deben ser las mismas de la solicitud. Un código sirve "
            + "una sola vez.")
    @ApiResponse(responseCode = "204", description = "Código correcto; quedó consumido")
    @ApiResponse(responseCode = "400", description = "Datos inválidos")
    @ApiResponse(responseCode = "401",
        description = "Código incorrecto (con intentosRestantes), vencido, ya usado o nunca pedido")
    @ApiResponse(responseCode = "403", description = "La cuenta no está ACTIVO")
    @ApiResponse(responseCode = "404", description = "El usuario no existe")
    @ApiResponse(responseCode = "429", description = "Intentos agotados: el código se invalidó")
    @PostMapping("/verificar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verificar(@PathVariable UUID id, @Valid @RequestBody VerificacionOtpDto verificacion) {
        servicio.verificar(id, verificacion.operacion(), verificacion.referencia(), verificacion.codigo());
    }
}
