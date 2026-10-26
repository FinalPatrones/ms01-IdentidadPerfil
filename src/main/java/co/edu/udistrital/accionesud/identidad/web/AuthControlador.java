package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio.SolicitudRegistro;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaRegistro;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudLoginDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudRegistroDto;
import co.edu.udistrital.accionesud.identidad.web.dto.SolicitudVerificacionMfaDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de autenticación (contratos.md de ms01). */
@RestController
@RequestMapping("/auth")
public class AuthControlador {

    private final RegistroServicio registro;
    private final AutenticacionServicio autenticacion;

    public AuthControlador(RegistroServicio registro, AutenticacionServicio autenticacion) {
        this.registro = registro;
        this.autenticacion = autenticacion;
    }

    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaRegistro registrar(@Valid @RequestBody SolicitudRegistroDto cuerpo) {
        return RespuestaRegistro.de(registro.registrar(new SolicitudRegistro(
            cuerpo.nombre(), cuerpo.apellido(), cuerpo.correo(), cuerpo.telefono(), cuerpo.contrasena())));
    }

    /** 202: la contraseña es correcta y el código va en camino; aún no hay token. */
    @PostMapping("/login")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DesafioMfa iniciarSesion(@Valid @RequestBody SolicitudLoginDto cuerpo) {
        return autenticacion.iniciarSesion(cuerpo.correo(), cuerpo.contrasena());
    }

    @PostMapping("/mfa/verificar")
    public TokenAcceso verificarMfa(@Valid @RequestBody SolicitudVerificacionMfaDto cuerpo) {
        return autenticacion.verificarMfa(cuerpo.correo(), cuerpo.codigo());
    }

    /**
     * Subpetición {@code auth_request} de inf01: si el token es válido responde
     * 204 con el usuario y sus roles en cabeceras para reenviarlos al servicio.
     * Un token inválido no llega aquí: Spring Security responde 401.
     */
    @GetMapping("/verificar")
    public ResponseEntity<Void> verificar(@AuthenticationPrincipal Jwt token) {
        List<String> roles = token.getClaimAsStringList(EmisorTokens.CLAIM_ROLES);
        return ResponseEntity.noContent()
            .header("X-Usuario-Id", token.getSubject())
            .header("X-Usuario-Roles", roles == null ? "" : String.join(",", roles))
            .header("X-Usuario-Estado", token.getClaimAsString(EmisorTokens.CLAIM_ESTADO))
            .build();
    }
}
