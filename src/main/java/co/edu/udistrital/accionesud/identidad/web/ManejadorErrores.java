package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.avatar.AlmacenNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.avatar.FotoInvalidaException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.ChatTelegramOcupadoException;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionNoPermitidaException;
import co.edu.udistrital.accionesud.identidad.servicio.CorreoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.CredencialesInvalidasException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaInactivaException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaNoOperaException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaSinVerificarException;
import co.edu.udistrital.accionesud.identidad.servicio.DatosRegistroInvalidosException;
import co.edu.udistrital.accionesud.identidad.servicio.DocumentoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.EnlaceTelegramInvalidoException;
import co.edu.udistrital.accionesud.identidad.servicio.EnviosAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.servicio.ReglaAdministracionException;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import co.edu.udistrital.accionesud.identidad.sesion.SesionInvalidaException;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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

    @ExceptionHandler({TelegramNoDisponibleException.class, EnlaceTelegramInvalidoException.class})
    ProblemDetail telegramNoEncontrado(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ChatTelegramOcupadoException.class)
    ProblemDetail chatTelegramOcupado(ChatTelegramOcupadoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler({IntentosMfaAgotadosException.class, EnviosAgotadosException.class})
    ProblemDetail intentosAgotados(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    @ExceptionHandler({CuentaInactivaException.class, CuentaNoOperaException.class})
    ProblemDetail inactiva(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler({PerfilNoDisponibleException.class, ReglaAdministracionException.class,
        CorreccionNoPermitidaException.class})
    ProblemDetail conflicto(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(SesionInvalidaException.class)
    ProblemDetail sesionInvalida(SesionInvalidaException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    /** 429 con {@code Retry-After} en segundos (mínimo 1). */
    @ExceptionHandler(DemasiadosIntentosException.class)
    ResponseEntity<ProblemDetail> demasiadosIntentos(DemasiadosIntentosException e) {
        long segundos = Math.max(1, e.getEspera().toSeconds());
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        problema.setProperty("reintentarEn", segundos);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, Long.toString(segundos))
            .body(problema);
    }

    /** Parámetros de ruta o de consulta con tipo o valor inválido (UUID, enum, números). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail parametroInvalido(MethodArgumentTypeMismatchException e) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Datos inválidos");
        problema.setProperty("errores", Map.of(e.getName(), "valor inválido"));
        return problema;
    }

    /** Restricciones sobre parámetros de consulta (p. ej. {@code tamano} de 1 a 100). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail parametrosInvalidos(HandlerMethodValidationException e) {
        Map<String, String> errores = new TreeMap<>();
        e.getParameterValidationResults().forEach(resultado -> resultado.getResolvableErrors().forEach(error ->
            errores.merge(String.valueOf(resultado.getMethodParameter().getParameterName()),
                String.valueOf(error.getDefaultMessage()), (a, b) -> a + "; " + b)));
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Datos inválidos");
        problema.setProperty("errores", errores);
        return problema;
    }

    @ExceptionHandler(FotoInvalidaException.class)
    ProblemDetail fotoInvalida(FotoInvalidaException e) {
        return ProblemDetail.forStatusAndDetail(e.getEstado(), e.getMessage());
    }

    /** Falta el campo {@code archivo} en el multipart, o el cuerpo no es multipart. */
    @ExceptionHandler({org.springframework.web.multipart.support.MissingServletRequestPartException.class,
        org.springframework.web.multipart.MultipartException.class})
    ProblemDetail sinArchivo() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Falta el archivo de la foto");
    }

    /** Más grande que el límite de Spring para multipart (512 KB). */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ProblemDetail archivoGrande() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "La foto supera 256 KB");
    }

    @ExceptionHandler(AlmacenNoDisponibleException.class)
    ProblemDetail almacenNoDisponible(AlmacenNoDisponibleException e) {
        LOG.warn("Avatares: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE, "No se pudo guardar o leer la foto; intente de nuevo");
    }

    @ExceptionHandler(EnvioMfaException.class)
    ProblemDetail envioFallido(EnvioMfaException e) {
        LOG.error("Fallo el envío del código MFA: {}", e.getCause() == null ? "" : e.getCause().getMessage());
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE, "No se pudo enviar el código de verificación; intente de nuevo");
    }
}
