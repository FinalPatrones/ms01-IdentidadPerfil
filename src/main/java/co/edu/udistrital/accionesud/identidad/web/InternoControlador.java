package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaDatosBroker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints {@code /interno/*}: solo existen en la red backend (inf01 responde 404
 * a {@code /interno/}) y no llevan JWT, igual que los de ms08.
 */
@RestController
@RequestMapping("/interno")
@Tag(name = OpenApiConfig.TAG_INTERNO)
public class InternoControlador {

    private final DatosBrokerServicio servicio;

    public InternoControlador(DatosBrokerServicio servicio) {
        this.servicio = servicio;
    }

    /** Datos para abrir la cuenta en el bróker (ms05, S3-06). 404 si no existen. */
    @Operation(summary = "Datos para abrir la cuenta en el bróker (ms05)",
        description = "Identificación, dirección, declaraciones, origen de fondos y acuerdos firmados. "
            + "Contienen datos personales: no registrar el cuerpo en logs.")
    @ApiResponse(responseCode = "200", description = "Datos del usuario")
    @ApiResponse(responseCode = "404", description = "El usuario no existe o no tiene datos del bróker")
    @GetMapping("/usuarios/{id}/datos-broker")
    public RespuestaDatosBroker datosBroker(@PathVariable UUID id) {
        return RespuestaDatosBroker.de(servicio.obtener(id));
    }
}
