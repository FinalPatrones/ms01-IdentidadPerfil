package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.cifrado.CifradoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.AceptacionAcuerdoRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.DatosBrokerServicio.DatosParaBroker;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatosBrokerServicioTest {

    /** Llave fija para que lo cifrado en datosDe() se pueda descifrar en el servicio. */
    static final CifradoDocumento CIFRADO = new CifradoDocumento("secreto-de-prueba", false);

    private UsuarioRepositorio usuarios;
    private DatosBrokerRepositorio datosBroker;
    private AceptacionAcuerdoRepositorio aceptaciones;
    private DatosBrokerServicio servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        datosBroker = mock(DatosBrokerRepositorio.class);
        aceptaciones = mock(AceptacionAcuerdoRepositorio.class);
        servicio = new DatosBrokerServicio(usuarios, datosBroker, aceptaciones, CIFRADO);
        ana = Fixtures.usuario("hash");
    }

    @Test
    void reuneElUsuarioSusDatosYSusAcuerdos() {
        DatosBroker datos = datosDe(ana);
        AceptacionAcuerdo firma = new AceptacionAcuerdo(
            ana.getId(), AceptacionAcuerdo.CLIENTE_ALPACA, "v1", Fixtures.AHORA, Fixtures.IP);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(datosBroker.findById(ana.getId())).thenReturn(Optional.of(datos));
        when(aceptaciones.findByUsuarioIdOrderByFirmadoEnAsc(ana.getId())).thenReturn(List.of(firma));

        DatosParaBroker resultado = servicio.obtener(ana.getId());

        assertThat(resultado.usuario()).isSameAs(ana);
        assertThat(resultado.datos()).isSameAs(datos);
        assertThat(resultado.acuerdos()).containsExactly(firma);
        assertThat(resultado.identificacion().numeroDocumento()).isEqualTo(Fixtures.DOCUMENTO);
        assertThat(datos.getNumeroDocumentoCifrado()).doesNotContain(Fixtures.DOCUMENTO);
        assertThat(resultado.toString()).doesNotContain(Fixtures.DOCUMENTO);
    }

    @Test
    void sinUsuarioOSinDatosEs404() {
        assertThatThrownBy(() -> servicio.obtener(ana.getId())).isInstanceOf(UsuarioNoEncontradoException.class);

        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        assertThatThrownBy(() -> servicio.obtener(ana.getId())).isInstanceOf(UsuarioNoEncontradoException.class);
    }

    static DatosBroker datosDe(Usuario usuario) {
        DatosBroker.Identificacion identificacion = Fixtures.identificacion(LocalDate.of(1998, 4, 12));
        return new DatosBroker(usuario.getId(), identificacion,
            new DatosBroker.DocumentoProtegido(CIFRADO.cifrar(identificacion.numeroDocumento()),
                CIFRADO.huella(identificacion.tipoDocumento(), identificacion.numeroDocumento())),
            Fixtures.direccion(), new DatosBroker.Declaraciones(false, true, false, false),
            EnumSet.of(OrigenFondos.AHORROS));
    }
}
