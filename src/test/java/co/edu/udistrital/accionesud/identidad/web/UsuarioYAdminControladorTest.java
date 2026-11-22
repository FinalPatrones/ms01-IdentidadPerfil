package co.edu.udistrital.accionesud.identidad.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.EventoNotificable;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrdenPortafolio;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaVisualizacion;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.TipoAvatar;
import co.edu.udistrital.accionesud.identidad.dominio.TipoOrden;
import co.edu.udistrital.accionesud.identidad.dominio.TipoVista;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio.DetalleUsuario;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContrasenaServicio;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio.VistaDatosBroker;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionNoPermitidaException;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicioTestAcceso;
import co.edu.udistrital.accionesud.identidad.servicio.DatosRegistroInvalidosException;
import co.edu.udistrital.accionesud.identidad.servicio.ExencionMfaServicio;
import co.edu.udistrital.accionesud.identidad.servicio.IdentificacionServicio;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio.VistaUsuario;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio.PreferenciasNotificacion;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ReglaAdministracionException;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Perfil, preferencias y administración con la seguridad real (roles del JWT). */
@WebMvcTest({UsuarioControlador.class, AdminUsuariosControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class, CookieSesion.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class UsuarioYAdminControladorTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmisorTokens emisor;

    @MockitoBean
    private PerfilServicio perfiles;

    @MockitoBean
    private PreferenciasServicio preferencias;

    @MockitoBean
    private ContrasenaServicio contrasenas;

    @MockitoBean
    private TelegramServicio telegram;

    @MockitoBean
    private AdministracionServicio administracion;

    @MockitoBean
    private ExencionMfaServicio exencion;

    @MockitoBean
    private ListaRevocacion revocacion;

    @MockitoBean
    private CorreccionDatosBrokerServicio correcciones;

    @MockitoBean
    private AvatarServicio avatares;

    @MockitoBean
    private IdentificacionServicio identificaciones;

    private Usuario ana;
    private Usuario admin;
    private String tokenAna;
    private String tokenAdmin;

    @BeforeEach
    void preparar() {
        ana = Fixtures.usuario("hash");
        admin = Usuario.nuevoInterno("admin@ejemplo.com", "Admin", "UD", Fixtures.TELEFONO,
            Set.of(Rol.ADMINISTRADOR), "hash", Fixtures.AHORA);
        tokenAna = "Bearer " + emisor.emitir(ana, false).accessToken();
        tokenAdmin = "Bearer " + emisor.emitir(admin, false).accessToken();
    }

    private MockHttpServletRequestBuilder conAna(MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", tokenAna);
    }

    private MockHttpServletRequestBuilder conAdmin(MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", tokenAdmin);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder peticion, String cuerpo) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    // Perfil ---------------------------------------------------------------------

    @Test
    void editarIdentificacionEsParcialYExponeLaSincronizacion() throws Exception {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        when(identificaciones.actualizar(eq(ana.getId()), any(), isNull()))
            .thenReturn(new VistaUsuario(ana, null, Fixtures.AHORA));
        mvc.perform(json(conAna(patch("/usuarios/me")),
                "{\"nombre\":\"Ana María\",\"direccion\":{\"ciudad\":\"Medellin\"}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sincronizacionBroker.estado").value("PENDIENTE"))
            .andExpect(jsonPath("$.sincronizacionBroker.versionDatos").value(1));
        verify(identificaciones).actualizar(ana.getId(),
            Map.of("nombre", "Ana María", "direccion.ciudad", "Medellin"), null);
        ana.resolverSincronizacionBroker(1, "Datos no aceptados", Fixtures.AHORA);
        when(perfiles.obtener(ana.getId())).thenReturn(new VistaUsuario(ana, null, Fixtures.AHORA));
        mvc.perform(conAna(get("/usuarios/me")))
            .andExpect(jsonPath("$.sincronizacionBroker.estado").value("RECHAZADO"))
            .andExpect(jsonPath("$.sincronizacionBroker.motivo").value("Datos no aceptados"));
    }

    @Test
    void editarIdentificacionValidaCamposYRequiereToken() throws Exception {
        mvc.perform(json(conAna(patch("/usuarios/me")), "{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(json(conAna(patch("/usuarios/me")),
                "{\"nombre\":\"  \",\"identificacion\":{\"paisCiudadania\":\"XXX\"}}"))
            .andExpect(status().isBadRequest());
        mvc.perform(json(patch("/usuarios/me"), "{\"nombre\":\"Ana\"}"))
            .andExpect(status().isUnauthorized());
        verify(identificaciones, never()).actualizar(any(), any(), any());
    }

    @Test
    void misDatosConPerfilYSinDatosSensibles() throws Exception {
        Perfil perfil = new Perfil(ana.getId(), NivelExperiencia.INTERMEDIO, Set.of("NASDAQ"), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        when(perfiles.obtener(ana.getId())).thenReturn(new VistaUsuario(ana, perfil, Fixtures.AHORA));
        when(avatares.vista(ana.getId())).thenReturn(new AvatarServicio.VistaAvatar(
            TipoAvatar.PREDETERMINADO, "#196EA9", "/api/usuarios/" + ana.getId() + "/avatar?v=p1"));

        mvc.perform(conAna(get("/usuarios/me")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(ana.getId().toString()))
            .andExpect(jsonPath("$.avatar.tipo").value("PREDETERMINADO"))
            .andExpect(jsonPath("$.avatar.color").value("#196EA9"))
            .andExpect(jsonPath("$.avatar.url").value("/api/usuarios/" + ana.getId() + "/avatar?v=p1"))
            .andExpect(jsonPath("$.premium").value(false))
            .andExpect(jsonPath("$.perfil.nivelExperiencia").value("INTERMEDIO"))
            .andExpect(jsonPath("$.perfil.interesesMercado[0]").value("NASDAQ"))
            .andExpect(jsonPath("$", not(hasKey("hashContrasena"))));
    }

    // Datos del bróker (HU-08 CA3) -----------------------------------------------

    private static final String CORRECCION = """
        {"nombre":"Ana","apellido":"Pérez","identificacion":{"tipoDocumento":"CC","numeroDocumento":"",
         "fechaNacimiento":"1990-01-15","paisCiudadania":"COL","paisNacimiento":"COL","paisResidenciaFiscal":"COL"},
         "direccion":{"linea":"Calle 1 # 2-3","ciudad":"Bogota","departamento":"Bogota DC","codigoPostal":"110111",
         "pais":"COL"}}""";

    @Test
    void misDatosDelBrokerMuestranElRechazoYElDocumentoEnmascarado() throws Exception {
        Perfil perfil = new Perfil(ana.getId(), NivelExperiencia.INTERMEDIO, Set.of(), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        perfil.aplicarCuentaBroker(null, Perfil.RECHAZADA, new Perfil.RechazoBroker(
            "state must contain only alphanumeric", Set.of("direccion.departamento"), false),
            Fixtures.AHORA, Fixtures.AHORA);
        DatosBroker datos = DatosBrokerServicioTestAcceso.datos(ana);
        when(correcciones.obtener(ana.getId())).thenReturn(new VistaDatosBroker(ana, perfil, datos,
            new DatosBroker.Identificacion(TipoDocumento.CC, "*******756", LocalDate.of(1990, 1, 15), "COL", "COL",
                "COL")));
        when(perfiles.obtener(ana.getId())).thenReturn(new VistaUsuario(ana, perfil, Fixtures.AHORA));

        mvc.perform(conAna(get("/usuarios/me/datos-broker")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.identificacion.numeroDocumento").value("*******756"))
            .andExpect(jsonPath("$.cuentaBrokerEstado").value("REJECTED"))
            .andExpect(jsonPath("$.rechazo.campos[0]").value("direccion.departamento"))
            .andExpect(jsonPath("$.corregible").value(true));
        mvc.perform(conAna(get("/usuarios/me")))
            .andExpect(jsonPath("$.perfil.cuentaBrokerRechazo.motivo").value("state must contain only alphanumeric"));
    }

    @Test
    void corregirMisDatosDelBrokerValidaYResponde409SiLaCuentaYaExiste() throws Exception {
        Perfil perfil = new Perfil(ana.getId(), NivelExperiencia.INTERMEDIO, Set.of(), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        perfil.marcarCorreccionEnviada(Fixtures.AHORA);
        DatosBroker datos = DatosBrokerServicioTestAcceso.datos(ana);
        when(correcciones.corregir(eq(ana.getId()), any())).thenReturn(new VistaDatosBroker(ana, perfil, datos,
            new DatosBroker.Identificacion(TipoDocumento.CC, "*******756", LocalDate.of(1990, 1, 15), "COL", "COL",
                "COL")));

        mvc.perform(json(conAna(put("/usuarios/me/datos-broker")), CORRECCION))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cuentaBrokerEstado").value("CORRECCION_ENVIADA"))
            .andExpect(jsonPath("$", not(hasKey("rechazo"))));
        mvc.perform(json(conAna(put("/usuarios/me/datos-broker")), CORRECCION.replace("\"CC\"", "\"RUT\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['identificacion.tipoDocumento']").exists());

        when(correcciones.corregir(eq(ana.getId()), any())).thenThrow(new CorreccionNoPermitidaException());
        mvc.perform(json(conAna(put("/usuarios/me/datos-broker")), CORRECCION))
            .andExpect(status().isConflict());
        mvc.perform(json(put("/usuarios/me/datos-broker"), CORRECCION)).andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenOConTokenRevocadoEs401() throws Exception {
        mvc.perform(get("/usuarios/me")).andExpect(status().isUnauthorized());

        when(revocacion.tokenRevocado(any())).thenReturn(true);
        mvc.perform(conAna(get("/usuarios/me"))).andExpect(status().isUnauthorized());
    }

    @Test
    void cambiarNivelValidaElCatalogo() throws Exception {
        when(perfiles.cambiarNivel(ana.getId(), NivelExperiencia.AVANZADO))
            .thenReturn(new VistaUsuario(ana, null, Fixtures.AHORA));

        mvc.perform(json(conAna(patch("/usuarios/me")), "{\"nivelExperiencia\":\"EXPERTO\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.nivelExperiencia").exists());
        mvc.perform(json(conAna(patch("/usuarios/me")), "{\"nivelExperiencia\":\"AVANZADO\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", not(hasKey("perfil"))));
    }

    @Test
    void unInternoSinPerfilRecibe409() throws Exception {
        when(perfiles.intereses(admin.getId())).thenThrow(new PerfilNoDisponibleException());

        mvc.perform(conAdmin(get("/usuarios/me/intereses")))
            .andExpect(status().isConflict())
            .andExpect(header().string("Content-Type", containsString("application/problem+json")));
    }

    @Test
    void interesesValidaCodigosYCantidades() throws Exception {
        mvc.perform(json(conAna(put("/usuarios/me/intereses")),
                "{\"interesesMercado\":[\"nyse\"],\"interesesSector\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['interesesMercado[0]']").exists())
            .andExpect(jsonPath("$.errores.interesesSector").exists());

        Perfil perfil = new Perfil(ana.getId(), NivelExperiencia.INTERMEDIO, Set.of("NYSE"), Set.of("SALUD"),
            Fixtures.AHORA);
        when(perfiles.reemplazarIntereses(ana.getId(), Set.of("NYSE"), Set.of("SALUD"))).thenReturn(perfil);
        mvc.perform(json(conAna(put("/usuarios/me/intereses")),
                "{\"interesesMercado\":[\"NYSE\"],\"interesesSector\":[\"SALUD\"]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.interesesSector[0]").value("SALUD"));
        when(perfiles.intereses(ana.getId())).thenReturn(perfil);
        mvc.perform(conAna(get("/usuarios/me/intereses"))).andExpect(jsonPath("$.interesesMercado[0]").value("NYSE"));
    }

    @Test
    void cambiarContrasenaBorraLaCookieYValidaLaNueva() throws Exception {
        mvc.perform(json(conAna(put("/usuarios/me/contrasena")),
                "{\"contrasenaActual\":\"Actual12345\",\"contrasenaNueva\":\"corta\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.contrasenaNueva").exists());

        mvc.perform(json(conAna(put("/usuarios/me/contrasena")),
                "{\"contrasenaActual\":\"Actual12345\",\"contrasenaNueva\":\"Nueva12345abc\"}"))
            .andExpect(status().isNoContent())
            .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(contrasenas).cambiar(ana.getId(), "Actual12345", "Nueva12345abc");
    }

    // Preferencias -------------------------------------------------------------

    @Test
    void notificacionesConsultaYReemplazo() throws Exception {
        when(preferencias.notificaciones(ana.getId())).thenReturn(PreferenciasNotificacion.predeterminadas());
        mvc.perform(conAna(get("/usuarios/me/preferencias/notificaciones")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.personalizadas").value(false))
            .andExpect(jsonPath("$.notificaciones.length()").value(8));

        when(preferencias.reemplazarNotificaciones(eq(ana.getId()), any()))
            .thenReturn(new PreferenciasNotificacion(true, Map.of(
                EventoNotificable.ORDEN_EJECUTADA, EnumSet.of(CanalNotificacion.WHATSAPP))));
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/notificaciones")),
                "{\"notificaciones\":[{\"evento\":\"ORDEN_EJECUTADA\",\"canales\":[\"WHATSAPP\"]}]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.notificaciones[0].canales[0]").value("WHATSAPP"));
    }

    @Test
    void conTelegramApagadoElCanalNoSeMuestraYEncendidoSi() throws Exception {
        when(preferencias.notificaciones(ana.getId())).thenReturn(new PreferenciasNotificacion(true, Map.of(
            EventoNotificable.ORDEN_EJECUTADA, EnumSet.of(CanalNotificacion.EMAIL, CanalNotificacion.TELEGRAM))));

        mvc.perform(conAna(get("/usuarios/me/preferencias/notificaciones")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.notificaciones[0].canales.length()").value(1))
            .andExpect(jsonPath("$.notificaciones[0].canales[0]").value("EMAIL"));

        when(telegram.disponible()).thenReturn(true);
        mvc.perform(conAna(get("/usuarios/me/preferencias/notificaciones")))
            .andExpect(jsonPath("$.notificaciones[0].canales.length()").value(2));
    }

    @Test
    void elegirTelegramSinVincularSeRechaza() throws Exception {
        doThrow(new DatosRegistroInvalidosException(Map.of("notificaciones", "vincula tu cuenta")))
            .when(telegram).validarSeleccion(ana.getId(), EnumSet.of(CanalNotificacion.TELEGRAM));

        mvc.perform(json(conAna(put("/usuarios/me/preferencias/notificaciones")),
                "{\"notificaciones\":[{\"evento\":\"ORDEN_EJECUTADA\",\"canales\":[\"TELEGRAM\"]}]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.notificaciones").exists());
        verify(preferencias, never()).reemplazarNotificaciones(any(), any());
    }

    @Test
    void notificacionesValidaEventosCanalesYRepetidos() throws Exception {
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/notificaciones")),
                "{\"notificaciones\":[{\"evento\":\"OTRO\",\"canales\":[\"FAX\"]}]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['notificaciones[0].evento']").exists())
            .andExpect(jsonPath("$.errores['notificaciones[0].canales[0]']").exists());
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/notificaciones")),
                "{\"notificaciones\":[{\"evento\":\"ALERTA_PRECIO\",\"canales\":[]},"
                    + "{\"evento\":\"ALERTA_PRECIO\",\"canales\":[\"SMS\"]}]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores['notificaciones[1].evento']").value("el evento está repetido"));
        verify(preferencias, never()).reemplazarNotificaciones(any(), any());
    }

    @Test
    void visualizacionYOperaciones() throws Exception {
        PreferenciaVisualizacion.Valores vista =
            new PreferenciaVisualizacion.Valores(TipoVista.LISTA, OrdenPortafolio.VALOR, true, new BigDecimal("2.5"));
        when(preferencias.visualizacion(ana.getId())).thenReturn(PreferenciaVisualizacion.Valores.PREDETERMINADOS);
        when(preferencias.reemplazarVisualizacion(ana.getId(), vista)).thenReturn(vista);
        mvc.perform(conAna(get("/usuarios/me/preferencias/visualizacion")))
            .andExpect(jsonPath("$.tipoVista").value("GRAFICO"));
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/visualizacion")),
                "{\"tipoVista\":\"LISTA\",\"orden\":\"VALOR\",\"ocultarMenorPeso\":true,\"umbralPesoPct\":2.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.umbralPesoPct").value(2.5));
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/visualizacion")),
                "{\"tipoVista\":\"TABLA\",\"orden\":\"VALOR\",\"umbralPesoPct\":80}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.tipoVista").exists())
            .andExpect(jsonPath("$.errores.ocultarMenorPeso").exists())
            .andExpect(jsonPath("$.errores.umbralPesoPct").exists());

        PreferenciaOperacion.Valores operacion = new PreferenciaOperacion.Valores(
            TipoOrden.LIMITE, new BigDecimal("5000.00"), true, new BigDecimal("1000.00"));
        when(preferencias.operaciones(ana.getId())).thenReturn(PreferenciaOperacion.Valores.PREDETERMINADOS);
        when(preferencias.reemplazarOperaciones(ana.getId(), operacion)).thenReturn(operacion);
        mvc.perform(conAna(get("/usuarios/me/preferencias/operaciones")))
            .andExpect(jsonPath("$.tipoOrdenDefecto").value("MERCADO"));
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/operaciones")),
                "{\"tipoOrdenDefecto\":\"LIMITE\",\"limiteDiarioUsd\":5000.00,\"dobleAutorizacion\":true,"
                    + "\"umbralDobleAutUsd\":1000.00}"))
            .andExpect(status().isOk());
        mvc.perform(json(conAna(put("/usuarios/me/preferencias/operaciones")),
                "{\"tipoOrdenDefecto\":\"TRAILING\",\"limiteDiarioUsd\":0.001,\"dobleAutorizacion\":false}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.tipoOrdenDefecto").exists())
            .andExpect(jsonPath("$.errores.limiteDiarioUsd").exists());
    }

    @Test
    void unaReglaDelServicioSeVuelve400ConElCampo() throws Exception {
        when(preferencias.reemplazarOperaciones(eq(ana.getId()), any())).thenThrow(new DatosRegistroInvalidosException(
            Map.of("umbralDobleAutUsd", "no puede superar el límite diario")));

        mvc.perform(json(conAna(put("/usuarios/me/preferencias/operaciones")),
                "{\"tipoOrdenDefecto\":\"LIMITE\",\"limiteDiarioUsd\":10,\"dobleAutorizacion\":true,"
                    + "\"umbralDobleAutUsd\":11}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.umbralDobleAutUsd").value("no puede superar el límite diario"));
    }

    // Administración -------------------------------------------------------------

    @Test
    void soloElAdministradorEntraYElIntentoDa403EnProblemJson() throws Exception {
        mvc.perform(conAna(get("/admin/usuarios")))
            .andExpect(status().isForbidden())
            .andExpect(header().string("Content-Type", containsString("application/problem+json")))
            .andExpect(jsonPath("$.status").value(403));
        mvc.perform(get("/admin/usuarios")).andExpect(status().isUnauthorized());
    }

    @Test
    void listarConFiltrosYPaginacionValidada() throws Exception {
        when(administracion.listar(Rol.INVERSIONISTA, EstadoUsuario.ACTIVO, "ana", 0, 20))
            .thenReturn(new PageImpl<>(List.of(ana)));

        mvc.perform(conAdmin(get("/admin/usuarios").param("rol", "INVERSIONISTA").param("estado", "ACTIVO")
                .param("texto", "ana")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.contenido[0].correo").value("ana@ejemplo.com"));
        mvc.perform(conAdmin(get("/admin/usuarios").param("tamano", "500").param("pagina", "-1")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.tamano").exists())
            .andExpect(jsonPath("$.errores.pagina").exists());
        mvc.perform(conAdmin(get("/admin/usuarios").param("rol", "REY")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.rol").exists());
        verify(administracion, never()).listar(isNull(), isNull(), isNull(), eq(-1), anyInt());
    }

    @Test
    void detalleConCertificacionY404() throws Exception {
        CertificacionComisionista.Datos certificacion =
            new CertificacionComisionista.Datos("AMV-1", "AMV", LocalDate.of(2030, 1, 1));
        when(administracion.detalle(ana.getId())).thenReturn(new DetalleUsuario(ana, certificacion));
        UUID otro = UUID.randomUUID();
        when(administracion.detalle(otro)).thenThrow(new UsuarioNoEncontradoException());

        mvc.perform(conAdmin(get("/admin/usuarios/" + ana.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.certificacion.numero").value("AMV-1"));
        mvc.perform(conAdmin(get("/admin/usuarios/" + otro))).andExpect(status().isNotFound());
        mvc.perform(conAdmin(get("/admin/usuarios/no-es-uuid"))).andExpect(status().isBadRequest());
    }

    @Test
    void crearValidaElCuerpo() throws Exception {
        mvc.perform(json(conAdmin(post("/admin/usuarios")),
                "{\"nombre\":\"\",\"correo\":\"x\",\"telefono\":\"300\",\"roles\":[\"REY\"],"
                    + "\"certificacion\":{\"numero\":\"#\",\"entidad\":\"\",\"vigenteHasta\":\"2020-01-01\"}}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.nombre").exists())
            .andExpect(jsonPath("$.errores.apellido").exists())
            .andExpect(jsonPath("$.errores.correo").exists())
            .andExpect(jsonPath("$.errores.telefono").exists())
            .andExpect(jsonPath("$.errores['roles[0]']").exists())
            .andExpect(jsonPath("$.errores['certificacion.numero']").exists())
            .andExpect(jsonPath("$.errores['certificacion.vigenteHasta']").exists());
    }

    @Test
    void crearDevuelve201ConElActorDelToken() throws Exception {
        Usuario carla = Usuario.nuevoInterno("carla@ejemplo.com", "Carla", "Ruiz", Fixtures.TELEFONO,
            Set.of(Rol.JUNTA_DIRECTIVA), "h", Fixtures.AHORA);
        when(administracion.crear(any(), eq(admin.getId()))).thenReturn(new DetalleUsuario(carla, null));

        mvc.perform(json(conAdmin(post("/admin/usuarios")),
                "{\"nombre\":\"Carla\",\"apellido\":\"Ruiz\",\"correo\":\"carla@ejemplo.com\","
                    + "\"telefono\":\"+573001112233\",\"roles\":[\"JUNTA_DIRECTIVA\"]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.roles[0]").value("JUNTA_DIRECTIVA"))
            .andExpect(jsonPath("$", not(hasKey("certificacion"))));
    }

    @Test
    void rolesYEstadoConSusReglas() throws Exception {
        when(administracion.cambiarRoles(eq(ana.getId()), eq(EnumSet.of(Rol.INVERSIONISTA, Rol.COMISIONISTA)),
            any(), eq(admin.getId()))).thenReturn(new DetalleUsuario(ana, null));
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/roles")),
                "{\"roles\":[\"INVERSIONISTA\",\"COMISIONISTA\"],\"certificacion\":{\"numero\":\"AMV-1\","
                    + "\"entidad\":\"AMV\",\"vigenteHasta\":\"2030-01-01\"}}"))
            .andExpect(status().isOk());
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/roles")), "{\"roles\":[]}"))
            .andExpect(status().isBadRequest());

        when(administracion.cambiarEstado(admin.getId(), EstadoUsuario.INACTIVO, "Prueba", admin.getId()))
            .thenThrow(new ReglaAdministracionException("No puede desactivar su propia cuenta"));
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + admin.getId() + "/estado")),
                "{\"estado\":\"INACTIVO\",\"motivo\":\"Prueba\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("No puede desactivar su propia cuenta"));
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/estado")),
                "{\"estado\":\"PENDIENTE_VERIFICACION\",\"motivo\":\"x\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.estado").exists())
            .andExpect(jsonPath("$.errores.motivo").exists());

        when(administracion.cambiarEstado(ana.getId(), EstadoUsuario.OPERACIONES_RESTRINGIDAS, "Revisión",
            admin.getId())).thenReturn(new DetalleUsuario(ana, null));
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/estado")),
                "{\"estado\":\"OPERACIONES_RESTRINGIDAS\",\"motivo\":\"Revisión\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void elAdministradorApagaYExigeElMfaDeUnUsuario() throws Exception {
        ana.eximirMfa(true, Fixtures.AHORA);
        when(exencion.cambiar(ana.getId(), false, admin.getId())).thenReturn(ana);

        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/mfa")), "{\"exigido\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mfaExento").value(true));
        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + ana.getId() + "/mfa")), "{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(json(conAna(patch("/admin/usuarios/" + ana.getId() + "/mfa")), "{\"exigido\":false}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void elAdministradorNoCambiaSuPropioMfa() throws Exception {
        when(exencion.cambiar(admin.getId(), false, admin.getId()))
            .thenThrow(new ReglaAdministracionException("No puede cambiar su propia verificación en dos pasos"));

        mvc.perform(json(conAdmin(patch("/admin/usuarios/" + admin.getId() + "/mfa")), "{\"exigido\":false}"))
            .andExpect(status().isConflict());
    }
}
