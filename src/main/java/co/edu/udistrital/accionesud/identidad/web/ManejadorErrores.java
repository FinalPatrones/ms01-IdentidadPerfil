package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.CorreoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.CredencialesInvalidasException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaSinVerificarException;
import co.edu.udistrital.accionesud.identidad.servicio.DatosRegistroInvalidosException;
import co.edu.udistrital.accionesud.identidad.servicio.DocumentoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.EnviosAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduce las excepciones a respuestas RFC 9457 (application/problem+json). */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail datosInvalidos(MethodArgumentNotValidException e) {
        Map<String, String> errores = new TreeMap<>();
        for (FieldError campo : e.getBindingResult().getFieldErrors()) {
            errores.merge(campo.getField(), campo.getDefaultMessage(), (a, b) -> a + "; " + b);
        }
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Datos inválidos");
        problema.setProperty("errores", errores);
        return problema;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail cuerpoIlegible() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "El cuerpo no es un JSON válido");
    }

    @ExceptionHandler(DatosRegistroInvalidosException.class)
    ProblemDetail reglaDeRegistro(DatosRegistroInvalidosException e) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Datos inválidos");
        problema.setProperty("errores", e.getErrores());
        return problema;
    }

    @ExceptionHandler({CorreoYaRegistradoException.class, DocumentoYaRegistradoException.class})
    ProblemDetail correoRepetido(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler({CredencialesInvalidasException.class, CodigoMfaVencidoException.class})
    ProblemDetail noAutorizado(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(CodigoMfaInvalidoException.class)
    ProblemDetail codigoInvalido(CodigoMfaInvalidoException e) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
        problema.setProperty("intentosRestantes", e.getIntentosRestantes());
        return problema;
    }

    @ExceptionHandler(CuentaSinVerificarException.class)
    ProblemDetail sinVerificar(CuentaSinVerificarException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(UsuarioNoEncontradoException.class)
    ProblemDetail noEncontrado(UsuarioNoEncontradoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({IntentosMfaAgotadosException.class, EnviosAgotadosException.class})
    ProblemDetail intentosAgotados(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    @ExceptionHandler(EnvioMfaException.class)
    ProblemDetail envioFallido(EnvioMfaException e) {
        LOG.error("Fallo el envío del código MFA: {}", e.getCause() == null ? "" : e.getCause().getMessage());
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE, "No se pudo enviar el código de verificación; intente de nuevo");
    }
}
