package co.edu.udistrital.accionesud.identidad.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesSesion;
import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.config.SeguridadConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.JwtConfig;
import co.edu.udistrital.accionesud.identidad.servicio.ContactoServicio;
import co.edu.udistrital.accionesud.identidad.servicio.ContactoServicio.Contacto;
import co.edu.udistrital.accionesud.identidad.servicio.UsuarioNoEncontradoException;
import co.edu.udistrital.accionesud.identidad.sesion.ListaRevocacion;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** {@code GET /interno/usuarios/{id}/contacto}: sin JWT (red backend) y 404 en problem+json. */
@WebMvcTest({ContactoInternoControlador.class, ManejadorErrores.class})
@Import({SeguridadConfig.class, JwtConfig.class, EmisorTokens.class, OpenApiConfig.class})
@EnableConfigurationProperties({PropiedadesMs01.class, PropiedadesSesion.class})
class ContactoInternoControladorTest {

    private static final UUID ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final String RUTA = "/interno/usuarios/" + ID + "/contacto";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ContactoServicio servicio;

    @MockitoBean
    private ListaRevocacion revocacion;

    @Test
    void sinTokenDevuelveElContacto() throws Exception {
        when(servicio.obtener(ID)).thenReturn(new Contacto(ID, "Ana", "ana@correo.com", "+573001234567"));

        mvc.perform(get(RUTA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.usuarioId").value(ID.toString()))
            .andExpect(jsonPath("$.nombre").value("Ana"))
            .andExpect(jsonPath("$.correo").value("ana@correo.com"))
            .andExpect(jsonPath("$.telefono").value("+573001234567"));
    }

    @Test
    void usuarioInexistenteDevuelve404() throws Exception {
        when(servicio.obtener(ID)).thenThrow(new UsuarioNoEncontradoException());

        mvc.perform(get(RUTA)).andExpect(status().isNotFound());
    }

    @Test
    void contactosPorRolSinToken() throws Exception {
        when(servicio.conRoles(List.of(Rol.ADMINISTRADOR, Rol.OFICIAL_CUMPLIMIENTO)))
            .thenReturn(List.of(new Contacto(ID, "Ana", "ana@correo.com", "+573001234567")));

        mvc.perform(get("/interno/usuarios/contactos")
                .param("rol", "ADMINISTRADOR").param("rol", "OFICIAL_CUMPLIMIENTO"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].usuarioId").value(ID.toString()))
            .andExpect(jsonPath("$[0].correo").value("ana@correo.com"));
    }

    @Test
    void rolDesconocidoDevuelve400() throws Exception {
        mvc.perform(get("/interno/usuarios/contactos").param("rol", "PIRATA"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void sinRolDevuelve400() throws Exception {
        mvc.perform(get("/interno/usuarios/contactos")).andExpect(status().isBadRequest());
    }
}
