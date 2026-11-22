package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoSincronizacionBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.HistorialIdentificacion;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.HistorialIdentificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class IdentificacionServicioTest {

    private DatosBrokerRepositorio datosBroker;
    private HistorialIdentificacionRepositorio historial;
    private OutboxRepositorio outbox;
    private IdentificacionServicio servicio;
    private Usuario ana;
    private DatosBroker datos;

    @BeforeEach
    void preparar() {
        UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
        datosBroker = mock(DatosBrokerRepositorio.class);
        historial = mock(HistorialIdentificacionRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        PerfilServicio perfiles = mock(PerfilServicio.class);
        servicio = new IdentificacionServicio(usuarios, datosBroker, historial, outbox,
            new FabricaEventos(JsonMapper.builder().build()), DatosBrokerServicioTest.CIFRADO,
            Fixtures.propiedadesRegistro(), perfiles, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
        ana = Fixtures.usuario("hash");
        datos = DatosBrokerServicioTest.datosDe(ana);
        when(usuarios.bloquearIdentificacion(ana.getId())).thenReturn(Optional.of(ana));
        when(datosBroker.findById(ana.getId())).thenReturn(Optional.of(datos));
    }

    @Test
    void guardaSoloCambiosConHistorialYEventoSinValoresPersonales() {
        String nombreAnterior = ana.getNombre();
        servicio.actualizar(ana.getId(), Map.of("nombre", "Nombre corregido", "direccion.ciudad", "Medellin"), null);

        assertThat(ana.getNombre()).isEqualTo("Nombre corregido");
        assertThat(datos.direccion().ciudad()).isEqualTo("Medellin");
        assertThat(ana.getVersionDatos()).isEqualTo(1);
        assertThat(ana.getSincronizacionBrokerEstado()).isEqualTo(EstadoSincronizacionBroker.PENDIENTE);
        ArgumentCaptor<HistorialIdentificacion> cambio = ArgumentCaptor.forClass(HistorialIdentificacion.class);
        verify(historial).save(cambio.capture());
        assertThat(cambio.getValue().getAnteriores()).containsEntry("nombre", nombreAnterior);
        assertThat(cambio.getValue().getNuevos()).containsOnlyKeys("nombre", "direccion.ciudad");
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo("DatosIdentificacionActualizados");
        assertThat(evento.getValue().getPayload()).contains("\"versionDatos\":1", "EDICION_PERFIL",
                "\"campos\":[\"direccion.ciudad\",\"nombre\"]", "eventId", "ocurridoEn")
            .doesNotContain("Nombre corregido", "Medellin", Fixtures.DOCUMENTO, "hash");
        assertThat(cambio.getValue().toString()).doesNotContain("Nombre corregido");
    }

    @Test
    void unCambioSinEfectoNoPublicaNiIncrementaVersion() {
        servicio.actualizar(ana.getId(), Map.of("nombre", ana.getNombre()), null);
        assertThat(ana.getVersionDatos()).isZero();
        assertThat(ana.getSincronizacionBrokerEstado()).isNull();
        verify(outbox, never()).save(any());
        verify(historial, never()).save(any());
    }

    @Test
    void unRechazoPermiteCorregirConNuevaVersionYLimpiaElMotivo() {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        ana.resolverSincronizacionBroker(1, "Revisar identidad", Fixtures.AHORA);
        servicio.actualizar(ana.getId(), Map.of("apellido", "Nuevo apellido"), null);

        assertThat(ana.getVersionDatos()).isEqualTo(2);
        assertThat(ana.getSincronizacionBrokerMotivo()).isNull();
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        assertThat(evento.getValue().getPayload()).contains("CORRECCION_RECHAZO", "\"versionDatos\":2");
    }

    @Test
    void laCorreccionReenviaLosOtrosCamposDeLaEdicionRechazada() {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        ana.resolverSincronizacionBroker(1, "Revisar dirección", Fixtures.AHORA);
        HistorialIdentificacion rechazado = new HistorialIdentificacion(ana.getId(), 1, "EDICION_PERFIL",
            Fixtures.AHORA, Map.of("nombre", "Anterior"), Map.of("nombre", ana.getNombre()));
        when(historial.findByUsuarioIdAndVersionDatos(ana.getId(), 1)).thenReturn(Optional.of(rechazado));

        servicio.actualizar(ana.getId(), Map.of("direccion.ciudad", "Medellin"), null);

        ArgumentCaptor<HistorialIdentificacion> cambio = ArgumentCaptor.forClass(HistorialIdentificacion.class);
        verify(historial).save(cambio.capture());
        assertThat(cambio.getValue().getNuevos())
            .containsEntry("nombre", ana.getNombre()).containsEntry("direccion.ciudad", "Medellin");
        assertThat(cambio.getValue().getVersionDatos()).isEqualTo(2);
        assertThat(cambio.getValue().getOrigen()).isEqualTo("CORRECCION_RECHAZO");
    }

    @Test
    void unaEdicionPendienteNoPuedeSerAdelantadaPorOtra() {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        assertThatThrownBy(() -> servicio.actualizar(ana.getId(), Map.of("nombre", "Otro nombre"), null))
            .isInstanceOf(ReglaAdministracionException.class);
        assertThat(ana.getVersionDatos()).isEqualTo(1);
        verify(outbox, never()).save(any());
    }

    @Test
    void elHistorialCifraAmbasVersionesDelDocumentoYLaLecturaInternaEsExacta() {
        servicio.actualizar(ana.getId(), Map.of(IdentificacionServicio.DOCUMENTO, "11223344"), null);
        ArgumentCaptor<HistorialIdentificacion> cambio = ArgumentCaptor.forClass(HistorialIdentificacion.class);
        verify(historial).save(cambio.capture());
        HistorialIdentificacion version = cambio.getValue();
        assertThat(version.getNuevos().get(IdentificacionServicio.DOCUMENTO)).isNotEqualTo("11223344");
        assertThat(DatosBrokerServicioTest.CIFRADO.descifrar(
            version.getAnteriores().get(IdentificacionServicio.DOCUMENTO))).isEqualTo(Fixtures.DOCUMENTO);
        when(historial.findByUsuarioIdAndVersionDatos(ana.getId(), 1)).thenReturn(Optional.of(version));
        // Un cambio posterior de datos actuales no altera lo que ms05 leerá para la versión 1.
        datos.corregir(datos.identificacion("99887766"), new DatosBroker.DocumentoProtegido(
            DatosBrokerServicioTest.CIFRADO.cifrar("99887766"), "huella"), datos.direccion());
        assertThat(servicio.obtenerVersion(ana.getId(), 1).campos())
            .containsOnly(Map.entry(IdentificacionServicio.DOCUMENTO, "11223344"));
        assertThat(servicio.obtenerVersion(ana.getId(), 1).toString()).doesNotContain("11223344");
    }

    @Test
    void cambiarSoloElTipoRecalculaLaHuellaConElNumeroActual() {
        servicio.actualizar(ana.getId(), Map.of("identificacion.tipoDocumento", "CE"), null);
        assertThat(datos.getTipoDocumento()).isEqualTo(TipoDocumento.CE);
        verify(datosBroker).existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(eq(TipoDocumento.CE),
            eq(DatosBrokerServicioTest.CIFRADO.huella(TipoDocumento.CE, Fixtures.DOCUMENTO)), eq(ana.getId()));
    }

    @Test
    void validaUnicidadEdadYListaPermitidaAntesDeGuardar() {
        when(datosBroker.existsByTipoDocumentoAndHuellaDocumentoAndUsuarioIdNot(any(), any(), any()))
            .thenReturn(true);
        assertThatThrownBy(() -> servicio.actualizar(ana.getId(),
            Map.of(IdentificacionServicio.DOCUMENTO, "11223344"), null))
            .isInstanceOf(DocumentoYaRegistradoException.class);
        assertThatThrownBy(() -> servicio.actualizar(ana.getId(),
            Map.of("identificacion.fechaNacimiento", "2020-01-01"), null))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> servicio.actualizar(ana.getId(), Map.of("correo", "otro@ejemplo.com"), null))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        verify(outbox, never()).save(any());
        verify(historial, never()).save(any());
    }

    @Test
    void sinUsuarioODatosOVersionEsUnErrorControlado() {
        when(datosBroker.findById(ana.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.actualizar(ana.getId(), Map.of("nombre", "Otro"), null))
            .isInstanceOf(PerfilNoDisponibleException.class);
        UUID otro = UUID.randomUUID();
        assertThatThrownBy(() -> servicio.actualizar(otro, Map.of("nombre", "Otro"), null))
            .isInstanceOf(UsuarioNoEncontradoException.class);
        when(historial.findByUsuarioIdAndVersionDatos(any(), anyInt())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.obtenerVersion(ana.getId(), 1))
            .isInstanceOf(UsuarioNoEncontradoException.class);
    }
}
