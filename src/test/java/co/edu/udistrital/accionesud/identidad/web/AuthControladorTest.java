package co.edu.udistrital.accionesud.identidad.web;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.CorreoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.CredencialesInvalidasException;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Capa web con la seguridad real (JWT firmado con la llave del contexto). */
@WebMvcTest({AuthControlador.class, JwksControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class})
@EnableConfigurationProperties(PropiedadesMs01.class)
class AuthControladorTest {

    private static final String REGISTRO_VALIDO = """
        {"nombre":"Ana","apellido":"Pérez","correo":"ana@ejemplo.com",
         "telefono":"+573001234567","contrasena":"Secreta123"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmisorTokens emisor;

    @MockitoBean
    private RegistroServicio registro;

    @MockitoBean
    private AutenticacionServicio autenticacion;

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    void registroDevuelve201SinDatosSensibles() throws Exception {
        Usuario ana = Fixtures.usuario("$2a$hash");
        when(registro.registrar(any())).thenReturn(ana);

        mvc.perform(json("/auth/registro", REGISTRO_VALIDO))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(ana.getId().toString()))
            .andExpect(jsonPath("$.correo").value("ana@ejemplo.com"))
            .andExpect(jsonPath("$.roles[0]").value("INVERSIONISTA"))
            .andExpect(jsonPath("$.estado").value("ACTIVO"))
            .andExpect(jsonPath("$", not(hasKey("hashContrasena"))))
            .andExpect(jsonPath("$", not(hasKey("telefono"))));
    }

    @Test
    void registroValidaLosCampos() throws Exception {
        String invalido = """
            {"nombre":"","apellido":"Pérez","correo":"no-es-correo",
             "telefono":"3001234567","contrasena":"corta"}""";

        mvc.perform(json("/auth/registro", invalido))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.nombre").exists())
            .andExpect(jsonPath("$.errores.correo").exists())
            .andExpect(jsonPath("$.errores.telefono").exists())
            .andExpect(jsonPath("$.errores.contrasena").exists());
        verify(registro, never()).registrar(any());
    }

    @Test
    void registroConCorreoRepetidoDa409() throws Exception {
        when(registro.registrar(any())).thenThrow(new CorreoYaRegistradoException());

        mvc.perform(json("/auth/registro", REGISTRO_VALIDO)).andExpect(status().isConflict());
    }

    @Test
    void cuerpoQueNoEsJsonDa400() throws Exception {
        mvc.perform(json("/auth/registro", "{no es json")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("El cuerpo no es un JSON válido"));
    }

    @Test
    void loginCorrectoDa202ConElDesafio() throws Exception {
        when(autenticacion.iniciarSesion("ana@ejemplo.com", "Secreta123"))
            .thenReturn(new DesafioMfa("sms", "+57******4567", 300));

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.canal").value("sms"))
            .andExpect(jsonPath("$.destino").value("+57******4567"))
            .andExpect(jsonPath("$.expiraEn").value(300));
    }

    @Test
    void loginIncorrectoDa401() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString())).thenThrow(new CredencialesInvalidasException());

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"x\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void loginConMs08CaidoDa503() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString()))
            .thenThrow(new EnvioMfaException("caído", new IllegalStateException("conexión rechazada")));

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isServiceUnavailable());
    }

    @Test
    void verificarMfaCorrectoDa200ConElToken() throws Exception {
        when(autenticacion.verificarMfa("ana@ejemplo.com", "123456"))
            .thenReturn(new TokenAcceso("jwt", "Bearer", 900));

        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"123456\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("jwt"))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiraEn").value(900));
    }

    @Test
    void verificarMfaValidaElFormatoDelCodigo() throws Exception {
        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"12ab\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.codigo").exists());
    }

    @Test
    void codigoIncorrectoDa401ConIntentosRestantes() throws Exception {
        when(autenticacion.verificarMfa(anyString(), anyString())).thenThrow(new CodigoMfaInvalidoException(3));

        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"000000\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.intentosRestantes").value(3));
    }

    @Test
    void codigoVencidoDa401() throws Exception {
        when(autenticacion.verificarMfa(anyString(), anyString())).thenThrow(new CodigoMfaVencidoException());

        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"000000\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void intentosAgotadosDa429() throws Exception {
        when(autenticacion.verificarMfa(anyString(), anyString())).thenThrow(new IntentosMfaAgotadosException());

        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"000000\"}"))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void verificarTokenValidoDa204ConCabecerasDelUsuario() throws Exception {
        Usuario ana = Fixtures.usuario("hash");
        String token = emisor.emitir(ana).accessToken();

        mvc.perform(get("/auth/verificar").header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent())
            .andExpect(header().string("X-Usuario-Id", ana.getId().toString()))
            .andExpect(header().string("X-Usuario-Roles", "INVERSIONISTA"))
            .andExpect(header().string("X-Usuario-Estado", "ACTIVO"));
    }

    @Test
    void verificarSinTokenOConTokenFalsoDa401() throws Exception {
        mvc.perform(get("/auth/verificar")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/verificar").header("Authorization", "Bearer abc.def.ghi"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void jwksEsPublicoYNoExponeLaPartePrivada() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
            .andExpect(jsonPath("$.keys[0].kid").exists())
            .andExpect(jsonPath("$.keys[0].n").exists())
            .andExpect(jsonPath("$.keys[0].d").doesNotExist())
            .andExpect(jsonPath("$.keys[0].p").doesNotExist());
    }
}
