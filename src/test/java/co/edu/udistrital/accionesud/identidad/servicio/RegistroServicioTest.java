package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.RegistroServicio.SolicitudRegistro;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class RegistroServicioTest {

    private static final SolicitudRegistro SOLICITUD = new SolicitudRegistro(
        "Ana", "Pérez", "Ana@Ejemplo.com", Fixtures.TELEFONO, "Secreta123");

    private final JsonMapper json = JsonMapper.builder().build();
    private UsuarioRepositorio usuarios;
    private OutboxRepositorio outbox;
    private BCryptPasswordEncoder codificador;
    private RegistroServicio servicio;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        codificador = new BCryptPasswordEncoder(4);
        servicio = new RegistroServicio(
            usuarios, outbox, codificador, json, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
    }

    @Test
    void creaUnInversionistaActivoConLaContrasenaHasheada() {
        Usuario usuario = servicio.registrar(SOLICITUD);

        assertThat(usuario.getCorreo()).isEqualTo("ana@ejemplo.com");
        assertThat(usuario.getRoles()).containsExactly(Rol.INVERSIONISTA);
        assertThat(usuario.getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        assertThat(usuario.getCreadoEn()).isEqualTo(Fixtures.AHORA);
        assertThat(usuario.getHashContrasena()).isNotEqualTo("Secreta123");
        assertThat(codificador.matches("Secreta123", usuario.getHashContrasena())).isTrue();
        verify(usuarios).saveAndFlush(usuario);
    }

    @Test
    void dejaUsuarioRegistradoEnElOutboxSinLaContrasena() {
        Usuario usuario = servicio.registrar(SOLICITUD);

        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        EventoOutbox guardado = evento.getValue();
        assertThat(guardado.getTipoEvento()).isEqualTo("UsuarioRegistrado");
        assertThat(guardado.getAgregadoTipo()).isEqualTo("Usuario");
        assertThat(guardado.getAgregadoId()).isEqualTo(usuario.getId());
        assertThat(guardado.getPublicadoEn()).isNull();
        assertThat(guardado.getCreadoEn()).isEqualTo(Fixtures.AHORA);

        JsonNode payload = json.readTree(guardado.getPayload());
        assertThat(payload.get("eventId").asString()).isEqualTo(guardado.getId().toString());
        assertThat(payload.get("usuarioId").asString()).isEqualTo(usuario.getId().toString());
        assertThat(payload.get("correo").asString()).isEqualTo("ana@ejemplo.com");
        assertThat(payload.get("telefono").asString()).isEqualTo(Fixtures.TELEFONO);
        assertThat(payload.get("roles").get(0).asString()).isEqualTo("INVERSIONISTA");
        assertThat(guardado.getPayload()).doesNotContain("Secreta123").doesNotContain("contrasena");
    }

    @Test
    void rechazaUnCorreoYaRegistradoSinImportarMayusculas() {
        when(usuarios.existsByCorreo("ana@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servicio.registrar(SOLICITUD)).isInstanceOf(CorreoYaRegistradoException.class);
        verify(usuarios, never()).saveAndFlush(any());
        verify(outbox, never()).save(any());
    }

    @Test
    void unRegistroSimultaneoTambienEsCorreoRepetido() {
        when(usuarios.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ux_usuario_correo"));

        assertThatThrownBy(() -> servicio.registrar(SOLICITUD)).isInstanceOf(CorreoYaRegistradoException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void laSolicitudNoImprimeLaContrasena() {
        assertThat(SOLICITUD.toString()).doesNotContain("Secreta123");
    }
}
