package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.CertificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ComisionistasServicioTest {

    private static Usuario comisionista(String nombre) {
        return Usuario.nuevoInterno(nombre.toLowerCase(Locale.ROOT) + "@x.co", nombre, "Ruiz", Fixtures.TELEFONO,
            Set.of(Rol.COMISIONISTA), "h", Fixtures.AHORA);
    }

    private static CertificacionComisionista certificacion(Usuario u, LocalDate vigencia) {
        CertificacionComisionista c = new CertificacionComisionista(u.getId());
        c.registrar(new CertificacionComisionista.Datos("AMV-0001", "AMV", vigencia), u.getId(), Fixtures.AHORA);
        return c;
    }

    @Test
    void soloLosCertificadosConCertificacionVigente() {
        UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
        CertificacionRepositorio certificaciones = mock(CertificacionRepositorio.class);
        Usuario vigente = comisionista("Ana");
        Usuario vencido = comisionista("Beto");
        Usuario sinCert = comisionista("Caro");
        when(usuarios.conRol(eq(Rol.COMISIONISTA), any())).thenReturn(List.of(vigente, vencido, sinCert));
        when(certificaciones.findAllById(any())).thenReturn(List.of(
            certificacion(vigente, LocalDate.of(2030, 1, 1)), certificacion(vencido, LocalDate.of(2020, 1, 1))));
        ComisionistasServicio servicio =
            new ComisionistasServicio(usuarios, certificaciones, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));

        List<ComisionistasServicio.Comisionista> lista = servicio.listar();

        assertThat(lista).extracting(ComisionistasServicio.Comisionista::nombre).containsExactly("Ana");
        assertThat(servicio.obtener(vigente.getId())).isPresent();
        assertThat(servicio.obtener(vencido.getId())).isEmpty();
    }
}
