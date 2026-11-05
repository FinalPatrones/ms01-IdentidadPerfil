package co.edu.udistrital.accionesud.identidad.web;

import static org.hamcrest.Matchers.hasKey;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.OperacionSensible;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaNoOperaException;
import co.edu.udistrital.accionesud.identidad.servicio.OtpOperacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** {@code /interno/usuarios/{id}/otp}: sin JWT (red backend) y con los errores en problem+json. */
@WebMvcTest({OtpInternoControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class OtpInternoControladorTest {

    private static final UUID ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final String RUTA = "/interno/usuarios/" + ID + "/otp";
    private static final String SOLICITUD = "{\"operacion\":\"RETIRO\",\"referencia\":\"USD:150.00\"}";
    private static final String VERIFICACION =
        "{\"operacion\":\"RETIRO\",\"referencia\":\"USD:150.00\",\"codigo\":\"123456\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private OtpOperacionServicio servicio;

    @MockitoBean
    private ListaRevocacion revocacion;

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    void solicitarSinTokenDevuelve202ConElDestinoEnmascarado() throws Exception {
        when(servicio.solicitar(ID, OperacionSensible.RETIRO, "USD:150.00"))
            .thenReturn(new DesafioMfa("correo", "an***@ejemplo.com", 300));

        mvc.perform(json(RUTA, SOLICITUD))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.canal").value("correo"))
            .andExpect(jsonPath("$.destino").value("an***@ejemplo.com"))
            .andExpect(jsonPath("$.expiraEn").value(300));
    }

    @Test
    void solicitarValidaLaOperacionYLaReferencia() throws Exception {
        mvc.perform(json(RUTA, "{\"operacion\":\"RETIRO\",\"referencia\":\"150 USD\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores", hasKey("referencia")));
        mvc.perform(json(RUTA, "{\"operacion\":\"COMPRA\",\"referencia\":\"USD:1.00\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(json("/interno/usuarios/no-es-uuid/otp", SOLICITUD))
            .andExpect(status().isBadRequest());
        verify(servicio, never()).solicitar(any(), any(), anyString());
    }

    @Test
    void solicitarTraduceLosErroresDelServicio() throws Exception {
        when(servicio.solicitar(ID, OperacionSensible.RETIRO, "USD:150.00"))
            .thenThrow(new DemasiadosIntentosException("Espere antes de pedir otro código", Duration.ofSeconds(42)))
            .thenThrow(new CuentaNoOperaException())
            .thenThrow(new UsuarioNoEncontradoException())
            .thenThrow(new EnvioMfaException("caído", null));

        mvc.perform(json(RUTA, SOLICITUD))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "42"))
            .andExpect(jsonPath("$.reintentarEn").value(42));
        mvc.perform(json(RUTA, SOLICITUD)).andExpect(status().isForbidden());
        mvc.perform(json(RUTA, SOLICITUD)).andExpect(status().isNotFound());
        mvc.perform(json(RUTA, SOLICITUD)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void verificarCorrectoDevuelve204() throws Exception {
        mvc.perform(json(RUTA + "/verificar", VERIFICACION)).andExpect(status().isNoContent());

        verify(servicio).verificar(ID, OperacionSensible.RETIRO, "USD:150.00", "123456");
    }

    @Test
    void verificarInformaIntentosVencimientoYBloqueo() throws Exception {
        doThrow(new CodigoMfaInvalidoException(2))
            .doThrow(new CodigoMfaVencidoException("El código venció o ya se usó; solicite uno nuevo"))
            .doThrow(new IntentosMfaAgotadosException("Se agotaron los intentos; solicite un código nuevo"))
            .when(servicio).verificar(ID, OperacionSensible.RETIRO, "USD:150.00", "123456");

        mvc.perform(json(RUTA + "/verificar", VERIFICACION))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.intentosRestantes").value(2));
        mvc.perform(json(RUTA + "/verificar", VERIFICACION))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$", org.hamcrest.Matchers.not(hasKey("intentosRestantes"))));
        mvc.perform(json(RUTA + "/verificar", VERIFICACION)).andExpect(status().isTooManyRequests());
    }

    @Test
    void verificarExigeUnCodigoDeSeisDigitos() throws Exception {
        mvc.perform(json(RUTA + "/verificar",
                "{\"operacion\":\"RETIRO\",\"referencia\":\"USD:150.00\",\"codigo\":\"12a\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores", hasKey("codigo")));
    }
}
