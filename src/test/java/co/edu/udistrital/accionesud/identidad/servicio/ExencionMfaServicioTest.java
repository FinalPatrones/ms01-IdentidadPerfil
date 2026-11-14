package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExencionMfaServicioTest {

    private UsuarioRepositorio usuarios;
    private VerificacionContactoServicio verificacion;
    private SesionServicio sesiones;
    private ExencionMfaServicio servicio;
    private Usuario admin;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        verificacion = mock(VerificacionContactoServicio.class);
        sesiones = mock(SesionServicio.class);
        servicio = new ExencionMfaServicio(
            usuarios, verificacion, sesiones, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
        admin = Usuario.nuevoInterno("admin@ejemplo.com", "Admin", "UD", Fixtures.TELEFONO,
            Set.of(Rol.ADMINISTRADOR), "h", Fixtures.AHORA);
    }

    private Usuario registrado(Usuario usuario) {
        when(usuarios.findById(usuario.getId())).thenReturn(Optional.of(usuario));
        return usuario;
    }

    @Test
    void apagarElMfaDeUnaCuentaPendienteLaActivaYLaMarca() {
        Usuario pendiente = registrado(Fixtures.usuarioPendiente("hash"));

        Usuario resultado = servicio.cambiar(pendiente.getId(), false, admin.getId());

        assertThat(resultado.isMfaExento()).isTrue();
        verify(verificacion).activarSinCodigo(pendiente);
        verify(usuarios).save(pendiente);
        verify(sesiones, never()).revocarTodas(pendiente);
    }

    @Test
    void volverAExigirloCierraTodasLasSesiones() {
        Usuario ana = registrado(Fixtures.usuario("hash"));
        ana.eximirMfa(true, Fixtures.AHORA);

        Usuario resultado = servicio.cambiar(ana.getId(), true, admin.getId());

        assertThat(resultado.isMfaExento()).isFalse();
        verify(sesiones).revocarTodas(ana);
        verifyNoInteractions(verificacion);
    }

    @Test
    void sinCambioNoGuardaNiCierraSesiones() {
        Usuario ana = registrado(Fixtures.usuario("hash"));

        servicio.cambiar(ana.getId(), true, admin.getId());

        verify(usuarios, never()).save(ana);
        verifyNoInteractions(sesiones);
    }

    @Test
    void nadieCambiaElSuyoNiElDeUnUsuarioInexistente() {
        registrado(admin);
        UUID otro = UUID.randomUUID();
        when(usuarios.findById(otro)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.cambiar(admin.getId(), false, admin.getId()))
            .isInstanceOf(ReglaAdministracionException.class);
        assertThatThrownBy(() -> servicio.cambiar(otro, false, admin.getId()))
            .isInstanceOf(UsuarioNoEncontradoException.class);
        assertThat(admin.isMfaExento()).isFalse();
    }
}
