package co.edu.udistrital.accionesud.identidad.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.servicio.ChatTelegramOcupadoException;
import co.edu.udistrital.accionesud.identidad.servicio.EnlaceTelegramInvalidoException;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio.EnlaceTelegram;
import co.edu.udistrital.accionesud.identidad.servicio.TelegramServicio.EstadoTelegram;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({TelegramControlador.class, TelegramInternoControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class TelegramControladorTest {

    private static final String TOKEN_VALIDO = "q1w2e3r4t5y6u7i8o9p0a1s2d3f4g5h6";
    private static final String VINCULO =
        "{\"token\":\"" + TOKEN_VALIDO + "\",\"chatId\":\"987654321\"}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmisorTokens emisor;

    @MockitoBean
    private TelegramServicio telegram;

    @MockitoBean
    private ListaRevocacion revocacion;

    private Usuario ana;
    private String bearer;

    @BeforeEach
    void preparar() {
        ana = Fixtures.usuario("hash");
        bearer = "Bearer " + emisor.emitir(ana, false).accessToken();
    }

    @Test
    void lasRutasDelUsuarioExigenSesion() throws Exception {
        mvc.perform(get("/usuarios/me/telegram")).andExpect(status().isUnauthorized());
        mvc.perform(post("/usuarios/me/telegram/enlace")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/usuarios/me/telegram")).andExpect(status().isUnauthorized());
    }

    @Test
    void estadoDelUsuarioDelToken() throws Exception {
        when(telegram.estado(ana.getId())).thenReturn(new EstadoTelegram(true, false));
        mvc.perform(get("/usuarios/me/telegram").header("Authorization", bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activo").value(true))
            .andExpect(jsonPath("$.vinculado").value(false));
    }

    @Test
    void generaElEnlace() throws Exception {
        when(telegram.generarEnlace(ana.getId())).thenReturn(new EnlaceTelegram("https://t.me/bot?start=x", 600));
        mvc.perform(post("/usuarios/me/telegram/enlace").header("Authorization", bearer))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.enlace").value("https://t.me/bot?start=x"))
            .andExpect(jsonPath("$.expiraEnSegundos").value(600));
    }

    @Test
    void conElCanalApagadoElEnlaceResponde404() throws Exception {
        when(telegram.generarEnlace(ana.getId())).thenThrow(new TelegramNoDisponibleException());
        mvc.perform(post("/usuarios/me/telegram/enlace").header("Authorization", bearer))
            .andExpect(status().isNotFound());
    }

    @Test
    void desvincula() throws Exception {
        mvc.perform(delete("/usuarios/me/telegram").header("Authorization", bearer))
            .andExpect(status().isNoContent());
        verify(telegram).desvincular(ana.getId());
    }

    private org.springframework.test.web.servlet.ResultActions vincular(String cuerpo) throws Exception {
        return mvc.perform(post("/interno/telegram/vinculos").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    @Test
    void elBotCompletaLaVinculacion() throws Exception {
        vincular(VINCULO).andExpect(status().isNoContent());
        verify(telegram).vincular(TOKEN_VALIDO, "987654321");
    }

    @Test
    void validaElFormatoDelTokenYDelChat() throws Exception {
        vincular("{\"token\":\"corto\",\"chatId\":\"-100\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.token").exists())
            .andExpect(jsonPath("$.errores.chatId").exists());
    }

    @Test
    void tokenInvalidoResponde404YChatOcupado409() throws Exception {
        doThrow(new EnlaceTelegramInvalidoException()).when(telegram).vincular(TOKEN_VALIDO, "987654321");
        vincular(VINCULO).andExpect(status().isNotFound());

        doThrow(new ChatTelegramOcupadoException()).when(telegram).vincular(TOKEN_VALIDO, "987654321");
        vincular(VINCULO).andExpect(status().isConflict());
    }

    @Test
    void entregaElChatAms08() throws Exception {
        when(telegram.chatDe(ana.getId())).thenReturn("987654321");
        mvc.perform(get("/interno/usuarios/" + ana.getId() + "/telegram"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.chatId").value("987654321"));
    }
}
