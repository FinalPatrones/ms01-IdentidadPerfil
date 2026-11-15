package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.servicio.ComisionistasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.web.dto.OperacionesDto;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaDatosBroker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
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
    private final PreferenciasServicio preferencias;
    private final ComisionistasServicio catalogoComisionistas;

    public InternoControlador(DatosBrokerServicio servicio, PreferenciasServicio preferencias,
            ComisionistasServicio comisionistas) {
        this.servicio = servicio;
        this.preferencias = preferencias;
        this.catalogoComisionistas = comisionistas;
    }

    /** Comisionistas habilitados y con certificación vigente (catálogo de ms12, escenario 6). */
    @Operation(summary = "Comisionistas habilitados y certificados (ms12)",
        description = "Rol COMISIONISTA, cuenta ACTIVO u OPERACIONES_RESTRINGIDAS y certificación sin vencer. "
            + "Sin correo ni teléfono.")
    @ApiResponse(responseCode = "200", description = "Lista por nombre")
    @GetMapping("/comisionistas")
    public List<ComisionistasServicio.Comisionista> comisionistas() {
        return catalogoComisionistas.listar();
    }

    @Operation(summary = "Un comisionista habilitado y certificado (ms12)")
    @ApiResponse(responseCode = "200", description = "Comisionista")
    @ApiResponse(responseCode = "404", description = "No existe, no es comisionista o su certificación venció")
    @GetMapping("/comisionistas/{id}")
    public ComisionistasServicio.Comisionista comisionista(@PathVariable UUID id) {
        return catalogoComisionistas.obtener(id).orElseThrow(UsuarioNoEncontradoException::new);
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

    /** Tipo de orden por defecto, límite diario y doble autorización (ms04, HU-14 CA2 · HU-32). */
    @Operation(summary = "Preferencias de operación de un usuario (ms04)",
        description = "Las predeterminadas si el usuario nunca las guardó (MERCADO, sin límite, sin doble "
            + "autorización).")
    @ApiResponse(responseCode = "200", description = "Preferencias")
    @ApiResponse(responseCode = "404", description = "El usuario no existe")
    @GetMapping("/usuarios/{id}/preferencias/operaciones")
    public OperacionesDto preferenciasOperacion(@PathVariable UUID id) {
        return OperacionesDto.de(preferencias.operaciones(id));
    }
}
