package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaRegistro;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudLoginDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudReenvioDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRegistroDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudVerificacionMfaDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de autenticación (contratos.md de ms01). */
@RestController
@RequestMapping("/auth")
public class AuthControlador {

    private static final String EJEMPLO_REGISTRO = """
        {"nombre":"Ana","apellido":"Pérez","correo":"ana@ejemplo.com","telefono":"+573001234567",
         "contrasena":"Secreta123",
         "identificacion":{"tipoDocumento":"CC","numeroDocumento":"1012345678","fechaNacimiento":"1998-04-12",
           "paisCiudadania":"COL","paisNacimiento":"COL","paisResidenciaFiscal":"COL"},
         "direccion":{"linea":"Calle 40 # 8-50","ciudad":"Bogotá","departamento":"Cundinamarca",
           "codigoPostal":"110231","pais":"COL"},
         "origenFondos":["EMPLEO","AHORROS"],
         "declaraciones":{"personaControl":false,"afiliadoBolsaFinra":false,
           "politicamenteExpuesto":false,"familiarExpuesto":false},
         "perfil":{"nivelExperiencia":"PRINCIPIANTE","interesesMercado":["NASDAQ"],
           "interesesSector":["TECNOLOGIA"]},
         "aceptaAcuerdoCliente":true}""";

    private final RegistroServicio registro;
    private final VerificacionContactoServicio verificacion;
    private final AutenticacionServicio autenticacion;

    public AuthControlador(
            RegistroServicio registro, VerificacionContactoServicio verificacion,
            AutenticacionServicio autenticacion) {
        this.registro = registro;
        this.verificacion = verificacion;
        this.autenticacion = autenticacion;
    }

    /**
     * 201: la cuenta queda PENDIENTE_VERIFICACION y el código va al correo o al teléfono (MS01_MFA_CANAL).
     * La IP de la firma del acuerdo es la de {@code X-Real-IP}, que fija inf01;
     * ms01 solo es alcanzable por la red backend, así que la cabecera es confiable.
     */
    @Operation(tags = OpenApiConfig.TAG_REGISTRO, summary = "Registrar un inversionista",
        description = "Crea la cuenta PENDIENTE_VERIFICACION con los datos que exige el bróker y envía el código "
            + "al correo (o al teléfono, según MS01_MFA_CANAL). Si ms08 falla, igual responde 201 con "
            + "verificacion.enviado=false.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(name = "Inversionista colombiano (datos ficticios)", value = EJEMPLO_REGISTRO))))
    @ApiResponse(responseCode = "201", description = "Cuenta creada; falta verificar el correo o el teléfono")
    @ApiResponse(responseCode = "400", description = "Datos inválidos: `errores` por campo (incluye menor de edad)")
    @ApiResponse(responseCode = "409", description = "Correo o documento ya registrado")
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaRegistro registrar(
            @Valid @RequestBody SolicitudRegistroDto cuerpo,
            @Parameter(description = "IP del cliente; la pone inf01 y queda en la firma del acuerdo")
            @RequestHeader(name = "X-Real-IP", required = false) String ipReal, HttpServletRequest peticion) {
        String ip = ipReal == null || ipReal.isBlank() ? peticion.getRemoteAddr() : ipReal.trim();
        Usuario usuario = registro.registrar(cuerpo.aSolicitud(), ip);
        return RespuestaRegistro.de(usuario, verificacion.iniciar(usuario));
    }

    /** 200: la cuenta pasa a ACTIVO y se publica {@code UsuarioRegistrado}. */
    @Operation(tags = OpenApiConfig.TAG_REGISTRO, summary = "Verificar el correo o el teléfono",
        description = "Valida el código, pasa la cuenta a ACTIVO y publica UsuarioRegistrado (outbox).")
    @ApiResponse(responseCode = "200", description = "Cuenta activa")
    @ApiResponse(responseCode = "401", description = "Código incorrecto (`intentosRestantes`), vencido o ya usado")
    @ApiResponse(responseCode = "429", description = "Se agotaron los intentos; pedir un código nuevo")
    @PostMapping("/registro/verificar")
    public RespuestaRegistro verificarRegistro(@Valid @RequestBody SolicitudVerificacionMfaDto cuerpo) {
        return RespuestaRegistro.de(verificacion.verificar(cuerpo.correo(), cuerpo.codigo()));
    }

    /** 202 siempre (exista o no el correo), salvo límite de envíos (429) o ms08 caído (503). */
    @Operation(tags = OpenApiConfig.TAG_REGISTRO, summary = "Reenviar el código de verificación",
        description = "Responde 202 exista o no el correo, para no revelar cuáles están registrados.")
    @ApiResponse(responseCode = "202", description = "Si la cuenta está pendiente, el código va en camino")
    @ApiResponse(responseCode = "429", description = "Límite de envíos en la ventana")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping("/registro/reenviar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void reenviarCodigoRegistro(@Valid @RequestBody SolicitudReenvioDto cuerpo) {
        verificacion.reenviar(cuerpo.correo());
    }

    /** 202: la contraseña es correcta y el código va en camino; aún no hay token. */
    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Iniciar sesión (paso 1: contraseña)",
        description = "Valida la contraseña y envía el código MFA. Aún no entrega token.")
    @ApiResponse(responseCode = "202", description = "Código enviado")
    @ApiResponse(responseCode = "401", description = "Correo o contraseña incorrectos (mismo mensaje en ambos casos)")
    @ApiResponse(responseCode = "403", description = "Cuenta sin verificar")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping("/login")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DesafioMfa iniciarSesion(@Valid @RequestBody SolicitudLoginDto cuerpo) {
        return autenticacion.iniciarSesion(cuerpo.correo(), cuerpo.contrasena());
    }

    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Iniciar sesión (paso 2: código MFA)",
        description = "Entrega el access token (JWT RS256).")
    @ApiResponse(responseCode = "200", description = "Token emitido")
    @ApiResponse(responseCode = "401", description = "Código incorrecto (`intentosRestantes`), vencido o ya usado")
    @ApiResponse(responseCode = "429", description = "Se agotaron los intentos; iniciar sesión de nuevo")
    @PostMapping("/mfa/verificar")
    public TokenAcceso verificarMfa(@Valid @RequestBody SolicitudVerificacionMfaDto cuerpo) {
        return autenticacion.verificarMfa(cuerpo.correo(), cuerpo.codigo());
    }

    /**
     * Subpetición {@code auth_request} de inf01: si el token es válido responde
     * 204 con el usuario y sus roles en cabeceras para reenviarlos al servicio.
     * Un token inválido no llega aquí: Spring Security responde 401.
     */
    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Validar un token (auth_request de inf01)",
        description = "Subpetición de inf01; no se publica en /api. Devuelve el usuario en cabeceras X-Usuario-*.",
        security = @SecurityRequirement(name = OpenApiConfig.JWT))
    @ApiResponse(responseCode = "204", description = "Token válido")
    @ApiResponse(responseCode = "401", description = "Falta, venció, está alterado o es de otro emisor")
    @GetMapping("/verificar")
    public ResponseEntity<Void> verificar(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        List<String> roles = token.getClaimAsStringList(EmisorTokens.CLAIM_ROLES);
        return ResponseEntity.noContent()
            .header("X-Usuario-Id", token.getSubject())
            .header("X-Usuario-Roles", roles == null ? "" : String.join(",", roles))
            .header("X-Usuario-Estado", token.getClaimAsString(EmisorTokens.CLAIM_ESTADO))
            .build();
    }
}
