package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesAdministracion;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdministradorInicialTest {

    private UsuarioRepositorio usuarios;
    private PasswordEncoder codificador;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        codificador = mock(PasswordEncoder.class);
        when(codificador.encode(anyString())).thenReturn("hash");
    }

    private AdministradorInicial con(String correo, String telefono) {
        return new AdministradorInicial(usuarios, codificador,
            new PropiedadesAdministracion(correo, telefono, "", null), Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
    }

    @Test
    void sinCorreoOConAdministradoresNoHaceNada() {
        con("", Fixtures.TELEFONO).run(null);
        when(usuarios.contarConRol(eq(Rol.ADMINISTRADOR), any())).thenReturn(1L);
        con("admin@ejemplo.com", Fixtures.TELEFONO).run(null);

        verify(usuarios, never()).save(any());
    }

    @Test
    void creaElAdministradorConNombrePredeterminado() {
        con("Admin@Ejemplo.com", Fixtures.TELEFONO).run(null);

        ArgumentCaptor<Usuario> creado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(creado.capture());
        assertThat(creado.getValue().getCorreo()).isEqualTo("admin@ejemplo.com");
        assertThat(creado.getValue().getNombre()).isEqualTo("Administrador");
        assertThat(creado.getValue().getApellido()).isEqualTo("Acciones UD");
        assertThat(creado.getValue().getRoles()).containsExactly(Rol.ADMINISTRADOR);
        assertThat(creado.getValue().getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
    }

    @Test
    void sinTelefonoValidoNoLoCrea() {
        con("admin@ejemplo.com", "3001234567").run(null);
        con("admin@ejemplo.com", null).run(null);

        verify(usuarios, never()).save(any());
    }

    @Test
    void siElCorreoExisteLeAgregaElRolSalvoQueEstePendiente() {
        Usuario ana = Fixtures.usuario("h");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(ana));
        con("ana@ejemplo.com", null).run(null);
        assertThat(ana.getRoles()).containsExactlyInAnyOrder(Rol.INVERSIONISTA, Rol.ADMINISTRADOR);

        Usuario pendiente = Fixtures.usuarioPendiente("h");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(pendiente));
        con("ana@ejemplo.com", null).run(null);
        assertThat(pendiente.getRoles()).containsExactly(Rol.INVERSIONISTA);
    }
}
