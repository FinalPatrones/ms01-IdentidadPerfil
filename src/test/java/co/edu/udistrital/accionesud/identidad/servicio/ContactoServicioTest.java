package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.ContactoServicio.Contacto;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContactoServicioTest {

    private final UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
    private final ContactoServicio servicio = new ContactoServicio(usuarios);

    @Test
    void devuelveNombreCorreoYTelefono() {
        Usuario ana = Fixtures.usuario("hash");
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));

        Contacto c = servicio.obtener(ana.getId());

        assertThat(c.usuarioId()).isEqualTo(ana.getId());
        assertThat(c.nombre()).isEqualTo(ana.getNombre());
        assertThat(c.correo()).isEqualTo(ana.getCorreo());
        assertThat(c.telefono()).isEqualTo(Fixtures.TELEFONO);
        assertThat(c.toString()).doesNotContain(ana.getCorreo()).contains(ana.getId().toString());
    }

    @Test
    void usuarioInexistente() {
        UUID id = UUID.randomUUID();
        when(usuarios.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.obtener(id)).isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void contactosPorRolSinRepetirAlQueTieneDosRoles() {
        Usuario ana = Fixtures.usuario("hash");
        Usuario luis = Fixtures.usuario("hash");
        when(usuarios.conRol(eq(Rol.ADMINISTRADOR), any())).thenReturn(List.of(ana));
        when(usuarios.conRol(eq(Rol.OFICIAL_CUMPLIMIENTO), any()))
            .thenReturn(List.of(ana, luis));

        List<Contacto> contactos = servicio.conRoles(List.of(Rol.OFICIAL_CUMPLIMIENTO, Rol.ADMINISTRADOR));

        assertThat(contactos).extracting(Contacto::usuarioId).containsExactly(ana.getId(), luis.getId());
    }
}
