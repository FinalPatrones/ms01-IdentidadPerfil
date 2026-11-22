package co.edu.udistrital.accionesud.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.TipoAvatar;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.InicioSesion;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ComisionistasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContrasenaServicio;
import co.edu.udistrital.accionesud.identidad.servicio.CorreoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.CredencialesInvalidasException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaInactivaException;
import co.edu.udistrital.accionesud.identidad.servicio.CuentaSinVerificarException;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio.DatosParaBroker;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio;
import co.edu.udistrital.accionesud.identidad.servicio.IdentificacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.DatosRegistroInvalidosException;
import co.edu.udistrital.accionesud.identidad.servicio.DocumentoYaRegistradoException;
import co.edu.udistrital.accionesud.identidad.servicio.EnviosAgotadosException;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio.SolicitudRegistro;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio.Verificacion;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import co.edu.udistrital.accionesud.identidad.sesion.SesionInvalidaException;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio.SesionEmitida;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Capa web con la seguridad real (JWT firmado con la llave del contexto). */
@WebMvcTest({AuthControlador.class, JwksControlador.class, InternoControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class, CookieSesion.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class AuthControladorTest {

    private static final String REGISTRO_VALIDO = """
        {"nombre":"Ana","apellido":"Pérez","correo":"ana@ejemplo.com",
         "telefono":"+573001234567","contrasena":"Secreta123",
         "identificacion":{"tipoDocumento":"CC","numeroDocumento":"1012345678","fechaNacimiento":"1998-04-12",
           "paisCiudadania":"COL","paisNacimiento":"COL","paisResidenciaFiscal":"COL"},
         "direccion":{"linea":"Calle 40 # 8-50","ciudad":"Bogotá","departamento":"Cundinamarca",
           "codigoPostal":"110231","pais":"COL"},
         "origenFondos":["EMPLEO","AHORROS"],
         "declaraciones":{"personaControl":false,"afiliadoBolsaFinra":false,
           "politicamenteExpuesto":false,"familiarExpuesto":false},
         "perfil":{"nivelExperiencia":"PRINCIPIANTE","interesesMercado":["NASDAQ"],"interesesSector":["TECNOLOGIA"]},
         "aceptaAcuerdoCliente":true,"autorizaTratamientoDatos":true}""";

    private static final SesionEmitida SESION = new SesionEmitida(
        new TokenAcceso("jwt", "Bearer", 900), "refresh-plano", Duration.ofDays(7));

    private static final Verificacion ENVIADA = new Verificacion("whatsapp", "+57******4567", 300, true);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmisorTokens emisor;

    @MockitoBean
    private RegistroServicio registro;

    @MockitoBean
    private VerificacionContactoServicio verificacion;

    @MockitoBean
    private AutenticacionServicio autenticacion;

    @MockitoBean
    private DatosBrokerServicio datosBroker;

    @MockitoBean
    private IdentificacionServicio identificaciones;

    @MockitoBean
    private SesionServicio sesiones;

    @MockitoBean
    private ContrasenaServicio contrasenas;

    @MockitoBean
    private PreferenciasServicio preferencias;

    @MockitoBean
    private ComisionistasServicio comisionistas;

    @MockitoBean
    private AvatarServicio avatares;

    @MockitoBean
    private ListaRevocacion revocacion;

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    void laVersionDeIdentificacionSeConsultaSoloPorLaRutaInterna() throws Exception {
        UUID usuarioId = UUID.randomUUID();
        when(identificaciones.obtenerVersion(usuarioId, 2)).thenReturn(
            new IdentificacionServicio.VersionIdentificacion(usuarioId, 2, Map.of("nombre", "Ana")));
        mvc.perform(get("/interno/usuarios/" + usuarioId + "/identificacion/versiones/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionDatos").value(2))
            .andExpect(jsonPath("$.campos.nombre").value("Ana"));
        when(identificaciones.obtenerVersion(usuarioId, 3)).thenThrow(new UsuarioNoEncontradoException());
        mvc.perform(get("/interno/usuarios/" + usuarioId + "/identificacion/versiones/3"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/usuarios/" + usuarioId + "/identificacion/versiones/2"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void registroDevuelve201PendienteConLaVerificacionYSinDatosSensibles() throws Exception {
        Usuario ana = Fixtures.usuarioPendiente("$2a$hash");
        when(registro.registrar(any(), eq(Fixtures.IP))).thenReturn(ana);
        when(verificacion.iniciar(ana)).thenReturn(ENVIADA);

        mvc.perform(json("/auth/registro", REGISTRO_VALIDO).header("X-Real-IP", Fixtures.IP))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(ana.getId().toString()))
            .andExpect(jsonPath("$.correo").value("ana@ejemplo.com"))
            .andExpect(jsonPath("$.roles[0]").value("INVERSIONISTA"))
            .andExpect(jsonPath("$.estado").value("PENDIENTE_VERIFICACION"))
            .andExpect(jsonPath("$.verificacion.canal").value("whatsapp"))
            .andExpect(jsonPath("$.verificacion.destino").value("+57******4567"))
            .andExpect(jsonPath("$.verificacion.enviado").value(true))
            .andExpect(jsonPath("$", not(hasKey("hashContrasena"))))
            .andExpect(jsonPath("$", not(hasKey("telefono"))))
            .andExpect(jsonPath("$", not(hasKey("identificacion"))));
    }

    @Test
    void registroConvierteLosCodigosYSinXRealIpUsaLaDelSocket() throws Exception {
        Usuario ana = Fixtures.usuarioPendiente("$2a$hash");
        when(registro.registrar(any(), any())).thenReturn(ana);

        mvc.perform(json("/auth/registro", REGISTRO_VALIDO)).andExpect(status().isCreated());

        ArgumentCaptor<SolicitudRegistro> solicitud = ArgumentCaptor.forClass(SolicitudRegistro.class);
        verify(registro).registrar(solicitud.capture(), eq(Fixtures.IP_LOCAL));
        assertThat(solicitud.getValue().identificacion().tipoDocumento()).isEqualTo(TipoDocumento.CC);
        assertThat(solicitud.getValue().identificacion().fechaNacimiento()).isEqualTo(LocalDate.of(1998, 4, 12));
        assertThat(solicitud.getValue().origenFondos()).containsExactlyInAnyOrder(
            OrigenFondos.EMPLEO, OrigenFondos.AHORROS);
        assertThat(solicitud.getValue().nivel()).isEqualTo(NivelExperiencia.PRINCIPIANTE);
        assertThat(solicitud.getValue().interesesSector()).containsExactly("TECNOLOGIA");
        assertThat(solicitud.getValue().direccion().pais()).isEqualTo("COL");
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
            .andExpect(jsonPath("$.errores.contrasena").exists())
            .andExpect(jsonPath("$.errores.identificacion").exists())
            .andExpect(jsonPath("$.errores.direccion").exists())
            .andExpect(jsonPath("$.errores.declaraciones").exists())
            .andExpect(jsonPath("$.errores.perfil").exists())
            .andExpect(jsonPath("$.errores.origenFondos").exists())
            .andExpect(jsonPath("$.errores.aceptaAcuerdoCliente").exists())
            .andExpect(jsonPath("$.errores.autorizaTratamientoDatos").exists());
        verify(registro, never()).registrar(any(), any());
    }

    @Test
    void registroValidaLosDatosDelBrokerCampoPorCampo() throws Exception {
        String invalido = REGISTRO_VALIDO
            .replace("\"tipoDocumento\":\"CC\"", "\"tipoDocumento\":\"NIT\"")
            .replace("\"paisNacimiento\":\"COL\"", "\"paisNacimiento\":\"CO\"")
            .replace("\"fechaNacimiento\":\"1998-04-12\"", "\"fechaNacimiento\":\"2999-01-01\"")
            .replace("\"origenFondos\":[\"EMPLEO\",\"AHORROS\"]", "\"origenFondos\":[\"LOTERIA\"]")
            .replace("\"politicamenteExpuesto\":false", "\"politicamenteExpuesto\":null")
            .replace("\"interesesSector\":[\"TECNOLOGIA\"]", "\"interesesSector\":[]")
            .replace("\"aceptaAcuerdoCliente\":true", "\"aceptaAcuerdoCliente\":false")
            .replace("\"autorizaTratamientoDatos\":true", "\"autorizaTratamientoDatos\":false");

        mvc.perform(json("/auth/registro", invalido))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['identificacion.tipoDocumento']").exists())
            .andExpect(jsonPath("$.errores['identificacion.paisNacimiento']").exists())
            .andExpect(jsonPath("$.errores['identificacion.fechaNacimiento']").exists())
            .andExpect(jsonPath("$.errores['origenFondos[0]']").exists())
            .andExpect(jsonPath("$.errores['declaraciones.politicamenteExpuesto']").exists())
            .andExpect(jsonPath("$.errores['perfil.interesesSector']").exists())
            .andExpect(jsonPath("$.errores.aceptaAcuerdoCliente").exists())
            .andExpect(jsonPath("$.errores.autorizaTratamientoDatos").exists());
        verify(registro, never()).registrar(any(), any());
    }

    @Test
    void registroDeUnMenorDa400ConElCampo() throws Exception {
        when(registro.registrar(any(), any())).thenThrow(new DatosRegistroInvalidosException(
            Map.of("identificacion.fechaNacimiento", "debe ser mayor de 18 años")));

        mvc.perform(json("/auth/registro", REGISTRO_VALIDO))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['identificacion.fechaNacimiento']").value("debe ser mayor de 18 años"));
    }

    @Test
    void registroConCorreoODocumentoRepetidoDa409() throws Exception {
        when(registro.registrar(any(), any())).thenThrow(new CorreoYaRegistradoException());
        mvc.perform(json("/auth/registro", REGISTRO_VALIDO)).andExpect(status().isConflict());

        doThrow(new DocumentoYaRegistradoException()).when(registro).registrar(any(), any());
        mvc.perform(json("/auth/registro", REGISTRO_VALIDO)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("Ya existe una cuenta con ese documento de identidad"));
    }

    @Test
    void verificarRegistroActivaLaCuenta() throws Exception {
        Usuario ana = Fixtures.usuario("$2a$hash");
        when(verificacion.verificar("ana@ejemplo.com", "123456")).thenReturn(ana);

        mvc.perform(json("/auth/registro/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"123456\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("ACTIVO"))
            .andExpect(jsonPath("$", not(hasKey("verificacion"))));
    }

    @Test
    void reenviarSiempreDa202SalvoElLimite() throws Exception {
        when(verificacion.reenviar(anyString())).thenReturn(Optional.empty());
        mvc.perform(json("/auth/registro/reenviar", "{\"correo\":\"nadie@ejemplo.com\"}"))
            .andExpect(status().isAccepted());

        doThrow(new EnviosAgotadosException()).when(verificacion).reenviar(anyString());
        mvc.perform(json("/auth/registro/reenviar", "{\"correo\":\"ana@ejemplo.com\"}"))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void loginDeUnaCuentaSinVerificarDa403() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString(), anyString()))
            .thenThrow(new CuentaSinVerificarException());

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void datosBrokerInternoNoPideTokenYDevuelveLosBloques() throws Exception {
        Usuario ana = Fixtures.usuario("$2a$hash");
        AceptacionAcuerdo firma = new AceptacionAcuerdo(
            ana.getId(), AceptacionAcuerdo.CLIENTE_ALPACA, "v1", Fixtures.AHORA, Fixtures.IP);
        DatosBroker.Identificacion identificacion = Fixtures.identificacion(LocalDate.of(1998, 4, 12));
        DatosBroker datos = new DatosBroker(ana.getId(), identificacion,
            new DatosBroker.DocumentoProtegido("cifrado", "huella"), Fixtures.direccion(),
            new DatosBroker.Declaraciones(false, true, false, false), EnumSet.of(OrigenFondos.AHORROS));
        when(datosBroker.obtener(ana.getId())).thenReturn(new DatosParaBroker(
            ana, datos, new DatosBroker.Identificacion(identificacion.tipoDocumento(), Fixtures.DOCUMENTO,
                identificacion.fechaNacimiento(), "COL", "COL", "COL"), List.of(firma)));

        mvc.perform(get("/interno/usuarios/" + ana.getId() + "/datos-broker"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.usuarioId").value(ana.getId().toString()))
            .andExpect(jsonPath("$.estado").value("ACTIVO"))
            .andExpect(jsonPath("$.contacto.telefono").value(Fixtures.TELEFONO))
            .andExpect(jsonPath("$.contacto.direccion.codigoPostal").value("110231"))
            .andExpect(jsonPath("$.identidad.numeroDocumento").value(Fixtures.DOCUMENTO))
            .andExpect(jsonPath("$.identidad.fechaNacimiento").value("1998-04-12"))
            .andExpect(jsonPath("$.identidad.origenFondos[0]").value("AHORROS"))
            .andExpect(jsonPath("$.declaraciones.afiliadoBolsaFinra").value(true))
            .andExpect(jsonPath("$.acuerdos[0].acuerdo").value("CLIENTE_ALPACA"))
            .andExpect(jsonPath("$.acuerdos[0].ip").value(Fixtures.IP));
    }

    @Test
    void laDocumentacionNoPideTokenYLlevaALaUi() throws Exception {
        mvc.perform(get("/docs/")).andExpect(status().isFound())
            .andExpect(header().string("Location", "/docs/index.html"));
        mvc.perform(get("/docs")).andExpect(status().isFound());
    }

    @Test
    void lasRutasPorDefectoDeSpringdocQuedanCerradas() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
    }

    @Test
    void datosBrokerDeUnUsuarioInexistenteDa404() throws Exception {
        UUID id = UUID.randomUUID();
        when(datosBroker.obtener(id)).thenThrow(new UsuarioNoEncontradoException());

        mvc.perform(get("/interno/usuarios/" + id + "/datos-broker")).andExpect(status().isNotFound());
    }

    @Test
    void cuerpoQueNoEsJsonDa400() throws Exception {
        mvc.perform(json("/auth/registro", "{no es json")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("El cuerpo no es un JSON válido"));
    }

    @Test
    void loginCorrectoDa202ConElDesafio() throws Exception {
        when(autenticacion.iniciarSesion(eq("ana@ejemplo.com"), eq("Secreta123"), eq(Fixtures.IP_LOCAL)))
            .thenReturn(InicioSesion.conCodigo(new DesafioMfa("sms", "+57******4567", 300)));

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.canal").value("sms"))
            .andExpect(jsonPath("$.destino").value("+57******4567"))
            .andExpect(jsonPath("$.expiraEn").value(300));
    }

    @Test
    void loginDeUnUsuarioSinMfaDa200ConLaSesion() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString(), anyString()))
            .thenReturn(InicioSesion.abierta(SESION));

        mvc.perform(json("/auth/login", "{\"correo\":\"prueba@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("jwt"))
            .andExpect(jsonPath("$.canal").doesNotExist())
            .andExpect(header().string("Set-Cookie", containsString("ud_refresh=refresh-plano")));
    }

    @Test
    void loginIncorrectoDa401() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString(), anyString()))
            .thenThrow(new CredencialesInvalidasException());

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"x\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void loginConMs08CaidoDa503() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString(), anyString()))
            .thenThrow(new EnvioMfaException("caído", new IllegalStateException("conexión rechazada")));

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"Secreta123\"}"))
            .andExpect(status().isServiceUnavailable());
    }

    @Test
    void verificarMfaCorrectoDa200ConElTokenYLaCookieDelRefresh() throws Exception {
        when(autenticacion.verificarMfa("ana@ejemplo.com", "123456")).thenReturn(SESION);

        mvc.perform(json("/auth/mfa/verificar", "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"123456\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("jwt"))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiraEn").value(900))
            .andExpect(jsonPath("$", not(hasKey("refresh"))))
            .andExpect(header().string("Set-Cookie", allOf(
                containsString("ud_refresh=refresh-plano"), containsString("HttpOnly"), containsString("Secure"),
                containsString("SameSite=Strict"), containsString("Path=/api/auth"),
                containsString("Max-Age=604800"))));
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
        String token = emisor.emitir(ana, true).accessToken();

        mvc.perform(get("/auth/verificar").header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent())
            .andExpect(header().string("X-Usuario-Id", ana.getId().toString()))
            .andExpect(header().string("X-Usuario-Roles", "INVERSIONISTA"))
            .andExpect(header().string("X-Usuario-Estado", "ACTIVO"))
            .andExpect(header().string("X-Usuario-Premium", "true"));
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

    @Test
    void refrescarLeeLaCookieYRotaLa() throws Exception {
        when(sesiones.refrescar("valor-viejo")).thenReturn(SESION);

        mvc.perform(post("/auth/token/refrescar").cookie(new Cookie("ud_refresh", "valor-viejo"))
                // Un Bearer vencido en una ruta pública se ignora en lugar de dar 401.
                .header("Authorization", "Bearer token.vencido.x"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("jwt"))
            .andExpect(header().string("Set-Cookie", containsString("ud_refresh=refresh-plano")));
    }

    @Test
    void refrescarInvalidoDa401YBorraLaCookie() throws Exception {
        when(sesiones.refrescar(null)).thenThrow(new SesionInvalidaException());

        mvc.perform(post("/auth/token/refrescar"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").exists())
            .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
    }

    @Test
    void logoutRevocaYBorraLaCookie() throws Exception {
        Usuario ana = Fixtures.usuario("hash");
        String token = emisor.emitir(ana, false).accessToken();

        mvc.perform(post("/auth/logout").header("Authorization", "Bearer " + token)
                .cookie(new Cookie("ud_refresh", "r")))
            .andExpect(status().isNoContent())
            .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(sesiones).cerrar(any(), eq("r"));
        mvc.perform(post("/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void reenviarMfaDa202YConLimiteDa429ConRetryAfter() throws Exception {
        mvc.perform(json("/auth/mfa/reenviar", "{\"correo\":\"ana@ejemplo.com\"}")).andExpect(status().isAccepted());

        when(autenticacion.reenviarCodigo(anyString()))
            .thenThrow(new DemasiadosIntentosException("Espere", Duration.ofMillis(300)));
        mvc.perform(json("/auth/mfa/reenviar", "{\"correo\":\"ana@ejemplo.com\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "1"))
            .andExpect(jsonPath("$.reintentarEn").value(1));
    }

    @Test
    void loginBloqueadoOInactivo() throws Exception {
        when(autenticacion.iniciarSesion(anyString(), anyString(), anyString()))
            .thenThrow(new DemasiadosIntentosException("Bloqueado", Duration.ofMinutes(15)))
            .thenThrow(new CuentaInactivaException());

        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"x\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "900"));
        mvc.perform(json("/auth/login", "{\"correo\":\"ana@ejemplo.com\",\"contrasena\":\"x\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void recuperarYRestablecerLaContrasena() throws Exception {
        mvc.perform(json("/auth/contrasena/recuperar", "{\"correo\":\"ana@ejemplo.com\"}"))
            .andExpect(status().isAccepted());
        verify(contrasenas).solicitar("ana@ejemplo.com");

        mvc.perform(json("/auth/contrasena/restablecer",
                "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"12\",\"contrasenaNueva\":\"sinnumeros\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.codigo").exists())
            .andExpect(jsonPath("$.errores.contrasenaNueva").exists());
        mvc.perform(json("/auth/contrasena/restablecer",
                "{\"correo\":\"ana@ejemplo.com\",\"codigo\":\"123456\",\"contrasenaNueva\":\"Nueva12345abc\"}"))
            .andExpect(status().isNoContent());
        verify(contrasenas).restablecer("ana@ejemplo.com", "123456", "Nueva12345abc");
    }

    @Test
    void preferenciasDeOperacionParaMs04SinToken() throws Exception {
        UUID id = UUID.randomUUID();
        when(preferencias.operaciones(id)).thenReturn(PreferenciaOperacion.Valores.PREDETERMINADOS);

        mvc.perform(get("/interno/usuarios/" + id + "/preferencias/operaciones"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tipoOrdenDefecto").value("MERCADO"))
            .andExpect(jsonPath("$.dobleAutorizacion").value(false));
    }

    @Test
    void comisionistasInternosSinTokenY404SiNoEsta() throws Exception {
        UUID id = UUID.randomUUID();
        when(comisionistas.listar()).thenReturn(List.of(new ComisionistasServicio.Comisionista(id, "Carlos", "Ruiz",
            EstadoUsuario.ACTIVO, new CertificacionComisionista.Datos("AMV-1", "AMV", LocalDate.of(2030, 1, 1)),
            "2026-10-01T00:00:00Z")));
        when(comisionistas.obtener(any())).thenReturn(Optional.empty());
        when(avatares.vistaInterna(id)).thenReturn(Optional.of(new AvatarServicio.VistaAvatar(TipoAvatar.FOTO,
            "#1F6FEB", "/api/usuarios/" + id + "/avatar?v=f1")));

        mvc.perform(get("/interno/comisionistas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nombre").value("Carlos"))
            .andExpect(jsonPath("$[0].avatar.tipo").value("FOTO"))
            .andExpect(jsonPath("$[0].avatar.url").value("/api/usuarios/" + id + "/avatar?v=f1"))
            .andExpect(jsonPath("$[0].certificacion.entidad").value("AMV"))
            .andExpect(jsonPath("$[0].correo").doesNotExist());
        mvc.perform(get("/interno/comisionistas/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void avatarInternoDeUnUsuarioY404SiNoExiste() throws Exception {
        UUID id = UUID.randomUUID();
        when(avatares.vistaInterna(any())).thenAnswer(i -> id.equals(i.getArgument(0))
            ? Optional.of(new AvatarServicio.VistaAvatar(TipoAvatar.PREDETERMINADO, "#2DA44E",
                "/api/usuarios/" + id + "/avatar?v=p1"))
            : Optional.empty());

        mvc.perform(get("/interno/usuarios/" + id + "/avatar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tipo").value("PREDETERMINADO"))
            .andExpect(jsonPath("$.color").value("#2DA44E"));
        mvc.perform(get("/interno/usuarios/" + UUID.randomUUID() + "/avatar")).andExpect(status().isNotFound());
    }
}
