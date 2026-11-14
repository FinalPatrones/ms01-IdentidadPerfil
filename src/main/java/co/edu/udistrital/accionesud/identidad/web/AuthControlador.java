package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.InicioSesion;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContrasenaServicio;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionInvalidaException;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio.SesionEmitida;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaRegistro;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudLoginDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudReenvioDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRegistroDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRestablecerDto;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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
    private final SesionServicio sesiones;
    private final ContrasenaServicio contrasenas;
    private final CookieSesion cookie;

    public AuthControlador(
            RegistroServicio registro, VerificacionContactoServicio verificacion,
            AutenticacionServicio autenticacion, SesionServicio sesiones, ContrasenaServicio contrasenas,
            CookieSesion cookie) {
        this.registro = registro;
        this.verificacion = verificacion;
        this.autenticacion = autenticacion;
        this.sesiones = sesiones;
        this.contrasenas = contrasenas;
        this.cookie = cookie;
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
            @RequestHeader(name = IpCliente.CABECERA, required = false) String ipReal, HttpServletRequest peticion) {
        Usuario usuario = registro.registrar(cuerpo.aSolicitud(), IpCliente.de(ipReal, peticion));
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

    /**
     * 202: la contraseña es correcta y el código va en camino; aún no hay token. 200 con la
     * sesión si el administrador le apagó el código al usuario (usuario de prueba).
     */
    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Iniciar sesión (paso 1: contraseña)",
        description = "Valida la contraseña y envía el código MFA. Aún no entrega token. Cada contraseña fallida "
            + "cuenta por correo y por IP; al llegar al máximo el login se bloquea un rato (429 con Retry-After). "
            + "Si el administrador le apagó la verificación en dos pasos al usuario, responde 200 con el access "
            + "token y la cookie ud_refresh, como el paso 2.")
    @ApiResponse(responseCode = "200", description = "Usuario exento del código: sesión abierta")
    @ApiResponse(responseCode = "202", description = "Código enviado")
    @ApiResponse(responseCode = "401", description = "Correo o contraseña incorrectos (mismo mensaje en ambos casos)")
    @ApiResponse(responseCode = "403", description = "Cuenta sin verificar o inactiva")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos; ver Retry-After")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping("/login")
    public ResponseEntity<?> iniciarSesion(
            @Valid @RequestBody SolicitudLoginDto cuerpo,
            @Parameter(hidden = true) @RequestHeader(name = IpCliente.CABECERA, required = false) String ipReal,
            HttpServletRequest peticion) {
        InicioSesion inicio =
            autenticacion.iniciarSesion(cuerpo.correo(), cuerpo.contrasena(), IpCliente.de(ipReal, peticion));
        if (inicio.sesionAbierta()) {
            return conSesion(inicio.sesion());
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(inicio.desafio());
    }

    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Iniciar sesión (paso 2: código MFA)",
        description = "Entrega el access token (JWT RS256) en el cuerpo y el refresh token en la cookie HttpOnly "
            + "ud_refresh (Path /api/auth, SameSite=Strict).")
    @ApiResponse(responseCode = "200", description = "Sesión abierta")
    @ApiResponse(responseCode = "401", description = "Código incorrecto (`intentosRestantes`), vencido o ya usado")
    @ApiResponse(responseCode = "429", description = "Se agotaron los intentos; el login queda bloqueado un rato")
    @PostMapping("/mfa/verificar")
    public ResponseEntity<TokenAcceso> verificarMfa(@Valid @RequestBody SolicitudVerificacionMfaDto cuerpo) {
        return conSesion(autenticacion.verificarMfa(cuerpo.correo(), cuerpo.codigo()));
    }

    /** 202 siempre que no haya límite: no revela si el correo tiene un login en curso. */
    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Reenviar el código MFA",
        description = "Solo si hay un login en curso. Exige 60 s entre envíos y un máximo por ventana (HU-10 CA3).")
    @ApiResponse(responseCode = "202", description = "Si hay un login en curso, el código nuevo va en camino")
    @ApiResponse(responseCode = "429", description = "Muy pronto (Retry-After) o límite de envíos de la ventana")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping("/mfa/reenviar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void reenviarCodigoMfa(@Valid @RequestBody SolicitudReenvioDto cuerpo) {
        autenticacion.reenviarCodigo(cuerpo.correo());
    }

    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Refrescar la sesión",
        description = "Lee el refresh token de la cookie ud_refresh, lo rota (un solo uso) y entrega un access "
            + "token nuevo con los roles, el estado y el premium actuales. Presentar un refresh token ya rotado "
            + "revoca todas las sesiones del usuario.")
    @ApiResponse(responseCode = "200", description = "Access token nuevo; la cookie trae el refresh token nuevo")
    @ApiResponse(responseCode = "401", description = "Sin cookie, vencida, revocada o reutilizada (la cookie se borra)")
    @PostMapping("/token/refrescar")
    public ResponseEntity<?> refrescar(HttpServletRequest peticion) {
        try {
            return conSesion(sesiones.refrescar(cookie.leer(peticion)));
        } catch (SesionInvalidaException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, cookie.borrar().toString())
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage()));
        }
    }

    @Operation(tags = OpenApiConfig.TAG_AUTENTICACION, summary = "Cerrar sesión",
        description = "Revoca el access token presentado (jwt:deny en db05) y el refresh token de la cookie. "
            + "Detrás de inf01 el token puede seguir aceptándose hasta 30 s por la caché de auth_request.",
        security = @SecurityRequirement(name = OpenApiConfig.JWT))
    @ApiResponse(responseCode = "204", description = "Sesión cerrada; la cookie se borra")
    @ApiResponse(responseCode = "401", description = "Sin token o token inválido")
    @PostMapping("/logout")
    public ResponseEntity<Void> cerrarSesion(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt token, HttpServletRequest peticion) {
        sesiones.cerrar(token, cookie.leer(peticion));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.borrar().toString()).build();
    }

    @Operation(tags = OpenApiConfig.TAG_CONTRASENA, summary = "Pedir el código de recuperación",
        description = "Envía un código de un solo uso al canal del MFA. Responde 202 exista o no el correo "
            + "(HU-11 CA1). También sirve para que un usuario interno defina su primera contraseña.")
    @ApiResponse(responseCode = "202", description = "Si la cuenta existe, el código va en camino")
    @ApiResponse(responseCode = "429", description = "Muy pronto (Retry-After) o límite de envíos de la ventana")
    @ApiResponse(responseCode = "503", description = "ms08 no pudo enviar el código")
    @PostMapping("/contrasena/recuperar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void recuperarContrasena(@Valid @RequestBody SolicitudReenvioDto cuerpo) {
        contrasenas.solicitar(cuerpo.correo());
    }

    @Operation(tags = OpenApiConfig.TAG_CONTRASENA, summary = "Restablecer la contraseña con el código",
        description = "Cambia la contraseña, cierra todas las sesiones (HU-11 CA2) y levanta el bloqueo del login.")
    @ApiResponse(responseCode = "204", description = "Contraseña cambiada")
    @ApiResponse(responseCode = "400", description = "Contraseña nueva inválida: `errores` por campo")
    @ApiResponse(responseCode = "401", description = "Código incorrecto (`intentosRestantes`), vencido o ya usado")
    @ApiResponse(responseCode = "429", description = "Se agotaron los intentos; pedir un código nuevo")
    @PostMapping("/contrasena/restablecer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecerContrasena(@Valid @RequestBody SolicitudRestablecerDto cuerpo) {
        contrasenas.restablecer(cuerpo.correo(), cuerpo.codigo(), cuerpo.contrasenaNueva());
    }

    private ResponseEntity<TokenAcceso> conSesion(SesionEmitida sesion) {
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie.crear(sesion.refresh(), sesion.duracionRefresh()).toString())
            .body(sesion.acceso());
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
    @ApiResponse(responseCode = "401", description = "Falta, venció, está alterado, es de otro emisor o fue revocado")
    @GetMapping("/verificar")
    public ResponseEntity<Void> verificar(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        List<String> roles = token.getClaimAsStringList(EmisorTokens.CLAIM_ROLES);
        return ResponseEntity.noContent()
            .header("X-Usuario-Id", token.getSubject())
            .header("X-Usuario-Roles", roles == null ? "" : String.join(",", roles))
            .header("X-Usuario-Estado", token.getClaimAsString(EmisorTokens.CLAIM_ESTADO))
            .header("X-Usuario-Premium", String.valueOf(Boolean.TRUE.equals(
                token.getClaimAsBoolean(EmisorTokens.CLAIM_PREMIUM))))
            .build();
    }
}
