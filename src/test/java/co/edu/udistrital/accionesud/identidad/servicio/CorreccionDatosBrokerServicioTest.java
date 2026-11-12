package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio.Correccion;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio.VistaDatosBroker;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class CorreccionDatosBrokerServicioTest {

    private UsuarioRepositorio usuarios;
    private DatosBrokerRepositorio datosBroker;
    private PerfilRepositorio perfiles;
    private OutboxRepositorio outbox;
    private CorreccionDatosBrokerServicio servicio;
    private Usuario ana;
    private Perfil perfil;
    private DatosBroker datos;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        datosBroker = mock(DatosBrokerRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        servicio = new CorreccionDatosBrokerServicio(usuarios, datosBroker, perfiles, outbox,
            new FabricaEventos(JsonMapper.builder().build()), DatosBrokerServicioTest.CIFRADO,
            Fixtures.propiedadesRegistro(), Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
        ana = Fixtures.usuario("hash");
        perfil = new Perfil(ana.getId(), NivelExperiencia.PRINCIPIANTE, Set.of(), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        perfil.aplicarCuentaBroker(null, Perfil.RECHAZADA,
            new Perfil.RechazoBroker("state must contain only alphanumeric", Set.of("direccion.departamento"), false),
            Fixtures.AHORA.minusSeconds(60), Fixtures.AHORA);
        datos = DatosBrokerServicioTest.datosDe(ana);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(perfiles.findById(ana.getId())).thenReturn(Optional.of(perfil));
        when(datosBroker.findById(ana.getId())).thenReturn(Optional.of(datos));
    }

    private Correccion correccion(String numero, LocalDate nacimiento) {
        return new Correccion(" Ana María ", "Pérez",
            new DatosBroker.Identificacion(TipoDocumento.CC, numero, nacimiento, "COL", "COL", "COL"),
            new DatosBroker.Direccion("Calle 1 # 2-3", "Bogota", "Bogota DC", "110111", "COL"));
    }

    @Test
    void muestraLosDatosConElDocumentoEnmascaradoYElRechazo() {
        VistaDatosBroker vista = servicio.obtener(ana.getId());

        assertThat(vista.identificacion().numeroDocumento()).endsWith(
            Fixtures.DOCUMENTO.substring(Fixtures.DOCUMENTO.length() - 3)).startsWith("*")
            .doesNotContain(Fixtures.DOCUMENTO);
        assertThat(vista.perfil().getCuentaBrokerCampos()).containsExactly("direccion.departamento");
        assertThat(vista.toString()).doesNotContain(Fixtures.DOCUMENTO);
    }

    @Test
    void corregirGuardaLosDatosYPublicaDatosBrokerActualizadosSinDatosPersonales() {
        VistaDatosBroker vista = servicio.corregir(ana.getId(), correccion("", LocalDate.of(1990, 1, 15)));

        assertThat(ana.getNombre()).isEqualTo("Ana María");
        assertThat(datos.direccion().departamento()).isEqualTo("Bogota DC");
        assertThat(perfil.getCuentaBrokerEstado()).isEqualTo(Perfil.CORRECCION_ENVIADA);
        assertThat(perfil.getCuentaBrokerCampos()).isEmpty();
        assertThat(vista.identificacion().numeroDocumento()).doesNotContain(Fixtures.DOCUMENTO);
        // El número no cambió: sigue el mismo cifrado.
        assertThat(DatosBrokerServicioTest.CIFRADO.descifrar(datos.getNumeroDocumentoCifrado()))
            .isEqualTo(Fixtures.DOCUMENTO);
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo("DatosBrokerActualizados");
        assertThat(evento.getValue().getPayload()).contains(ana.getId().toString())
            .doesNotContain("Bogota").doesNotContain("Ana");
    }

    @Test
    void unDocumentoNuevoSeCifraYDebeSerUnico() {
        servicio.corregir(ana.getId(), correccion("99887766", LocalDate.of(1990, 1, 15)));
        assertThat(DatosBrokerServicioTest.CIFRADO.descifrar(datos.getNumeroDocumentoCifrado())).isEqualTo("99887766");

        when(datosBroker.existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(eq(TipoDocumento.CC), any(),
            eq(ana.getId()))).thenReturn(true);
        assertThatThrownBy(() -> servicio.corregir(ana.getId(), correccion("11223344", LocalDate.of(1990, 1, 15))))
            .isInstanceOf(DocumentoYaRegistradoException.class);
    }

    @Test
    void conLaCuentaYaAbiertaNoSePuedeCorregir() {
        perfil.aplicarCuentaBroker("acc-1", "ACTIVE", Fixtures.AHORA, Fixtures.AHORA);

        assertThatThrownBy(() -> servicio.corregir(ana.getId(), correccion("", LocalDate.of(1990, 1, 15))))
            .isInstanceOf(CorreccionNoPermitidaException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void unMenorDeEdadEsInvalido() {
        assertThatThrownBy(() -> servicio.corregir(ana.getId(), correccion("", LocalDate.of(2015, 1, 1))))
            .isInstanceOf(DatosRegistroInvalidosException.class);
    }

    @Test
    void sinPerfilEs409YSinUsuarioEs404() {
        when(perfiles.findById(ana.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.obtener(ana.getId())).isInstanceOf(PerfilNoDisponibleException.class);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.corregir(ana.getId(), correccion("", LocalDate.of(1990, 1, 15))))
            .isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void enmascaraDejandoTresDigitos() {
        assertThat(CorreccionDatosBrokerServicio.enmascarar("1029384756")).isEqualTo("*******756");
        assertThat(CorreccionDatosBrokerServicio.enmascarar("12")).isEqualTo("**");
    }
}
