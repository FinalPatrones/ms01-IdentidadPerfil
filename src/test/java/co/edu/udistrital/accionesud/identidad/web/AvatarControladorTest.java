package co.edu.udistrital.accionesud.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.avatar.AlmacenNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.avatar.FotoInvalidaException;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.TipoAvatar;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.Imagen;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.VistaAvatar;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Foto de perfil y avatar (AUD-232) con la seguridad real. */
@WebMvcTest({AvatarControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class, CookieSesion.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class AvatarControladorTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmisorTokens emisor;

    @MockitoBean
    private AvatarServicio avatares;

    @MockitoBean
    private ListaRevocacion revocacion;

    private Usuario ana;
    private String tokenAna;
    private String tokenComisionista;
    private Usuario comisionista;

    @BeforeEach
    void preparar() {
        ana = Fixtures.usuario("hash");
        comisionista = Usuario.nuevoInterno("com@x.co", "Carla", "Mesa", Fixtures.TELEFONO,
            Set.of(Rol.COMISIONISTA), "hash", Fixtures.AHORA);
        tokenAna = "Bearer " + emisor.emitir(ana, false).accessToken();
        tokenComisionista = "Bearer " + emisor.emitir(comisionista, false).accessToken();
    }

    private MockMultipartHttpServletRequestBuilder subida(byte[] contenido) {
        MockMultipartHttpServletRequestBuilder peticion = multipart("/usuarios/me/avatar");
        peticion.file(new MockMultipartFile("archivo", "foto.png", "image/png", contenido));
        peticion.with(r -> {
            r.setMethod("PUT");
            return r;
        });
        return peticion;
    }

    @Test
    void subeLaFotoYDevuelveElAvatarNuevo() throws Exception {
        when(avatares.subirFoto(eq(ana.getId()), any())).thenReturn(
            new VistaAvatar(TipoAvatar.FOTO, "#196EA9", "/api/usuarios/" + ana.getId() + "/avatar?v=f1"));

        mvc.perform(subida(PNG).header("Authorization", tokenAna))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tipo").value("FOTO"))
            .andExpect(jsonPath("$.color").value("#196EA9"))
            .andExpect(jsonPath("$.url").value("/api/usuarios/" + ana.getId() + "/avatar?v=f1"));
    }

    @Test
    void sinTokenNoSube() throws Exception {
        mvc.perform(subida(PNG)).andExpect(status().isUnauthorized());
    }

    @Test
    void erroresDeLaFotoConSuCodigo() throws Exception {
        when(avatares.subirFoto(eq(ana.getId()), any()))
            .thenThrow(new FotoInvalidaException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "La foto debe llegar como PNG"));
        mvc.perform(subida(PNG).header("Authorization", tokenAna))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.detail").value("La foto debe llegar como PNG"));

        when(avatares.subirFoto(eq(ana.getId()), any())).thenThrow(new AlmacenNoDisponibleException("caído"));
        mvc.perform(subida(PNG).header("Authorization", tokenAna)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void sinArchivoEs400() throws Exception {
        MockMultipartHttpServletRequestBuilder peticion = multipart("/usuarios/me/avatar");
        peticion.file(new MockMultipartFile("otro", "x.png", "image/png", PNG));
        peticion.with(r -> {
            r.setMethod("PUT");
            return r;
        });
        mvc.perform(peticion.header("Authorization", tokenAna)).andExpect(status().isBadRequest());
    }

    @Test
    void quitarLaFoto() throws Exception {
        when(avatares.quitarFoto(ana.getId())).thenReturn(
            new VistaAvatar(TipoAvatar.PREDETERMINADO, "#196EA9", "/api/usuarios/" + ana.getId() + "/avatar?v=p1"));
        mvc.perform(delete("/usuarios/me/avatar").header("Authorization", tokenAna))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tipo").value("PREDETERMINADO"));
    }

    @Test
    void sirveLaFotoConCacheDeUnAnoYEtag() throws Exception {
        when(avatares.imagen(ana.getId(), EnumSet.of(Rol.INVERSIONISTA), ana.getId()))
            .thenReturn(new Imagen(PNG, AvatarServicio.PNG, "abc123"));

        mvc.perform(get("/usuarios/{id}/avatar", ana.getId()).header("Authorization", tokenAna))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"))
            .andExpect(content().bytes(PNG))
            .andExpect(header().string("ETag", "\"abc123\""))
            .andExpect(header().string("Cache-Control", "max-age=31536000, private, immutable"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().doesNotExist("Content-Security-Policy"));

        mvc.perform(get("/usuarios/{id}/avatar", ana.getId()).header("Authorization", tokenAna)
                .header("If-None-Match", "\"abc123\""))
            .andExpect(status().isNotModified());
    }

    @Test
    void elSvgVaConPoliticaDeContenido() throws Exception {
        when(avatares.imagen(comisionista.getId(), EnumSet.of(Rol.COMISIONISTA), ana.getId()))
            .thenReturn(new Imagen("<svg/>".getBytes(StandardCharsets.UTF_8), AvatarServicio.SVG, "p1-196EA9"));
        mvc.perform(get("/usuarios/{id}/avatar", ana.getId()).header("Authorization", tokenComisionista))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/svg+xml"))
            .andExpect(header().string("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'"));
    }

    @Test
    void sinPermisoEs404() throws Exception {
        when(avatares.imagen(any(), any(), eq(comisionista.getId()))).thenThrow(new UsuarioNoEncontradoException());
        mvc.perform(get("/usuarios/{id}/avatar", comisionista.getId()).header("Authorization", tokenAna))
            .andExpect(status().isNotFound());
    }
}
