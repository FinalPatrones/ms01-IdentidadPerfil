package co.edu.udistrital.accionesud.identidad.eventos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoSincronizacionBroker;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.ProcesadorEventos.Resultado;
import co.edu.udistrital.accionesud.identidad.repositorio.InboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.EstadoServicio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ProcesadorEventosTest {

    private static final Instant DESPUES = Fixtures.AHORA.plusSeconds(3600);

    private final JsonMapper json = JsonMapper.builder().build();
    private InboxRepositorio inbox;
    private UsuarioRepositorio usuarios;
    private PerfilRepositorio perfiles;
    private EstadoServicio estados;
    private SesionServicio sesiones;
    private ProcesadorEventos procesador;
    private Usuario ana;
    private Perfil perfil;

    @BeforeEach
    void preparar() {
        inbox = mock(InboxRepositorio.class);
        usuarios = mock(UsuarioRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        estados = mock(EstadoServicio.class);
        sesiones = mock(SesionServicio.class);
        procesador = new ProcesadorEventos(inbox, usuarios, perfiles, estados, sesiones,
            Clock.fixed(DESPUES, ZoneOffset.UTC));
        ana = Fixtures.usuario("h");
        perfil = new Perfil(ana.getId(), NivelExperiencia.INTERMEDIO, Set.of(), Set.of("TECNOLOGIA"), Fixtures.AHORA);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(usuarios.bloquearIdentificacion(ana.getId())).thenReturn(Optional.of(ana));
        when(perfiles.findById(ana.getId())).thenReturn(Optional.of(perfil));
        when(inbox.registrar(any(), anyString(), any())).thenReturn(1);
        when(estados.cambiar(any(), any(), any(), any())).thenReturn(true);
    }

    private EventoRecibido evento(String tipo, Instant ocurrido, String extra) {
        String cuerpo = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"tipo\":\"" + tipo + "\",\"version\":1,"
            + "\"productor\":\"ms09\",\"ocurridoEn\":\"" + ocurrido + "\",\"usuarioId\":\"" + ana.getId() + "\""
            + extra + "}";
        return EventoRecibido.de(json.readTree(cuerpo));
    }

    @Test
    void confirmaLaVersionPendienteEIgnoraOtraRespuestaInclusoConOtroId() {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        assertThat(procesador.procesar(evento(ProcesadorEventos.CUENTA_BROKER_ACTUALIZADA, DESPUES,
            ",\"versionDatos\":1"))).isEqualTo(Resultado.APLICADO);
        assertThat(ana.getSincronizacionBrokerEstado()).isEqualTo(EstadoSincronizacionBroker.SINCRONIZADO);
        assertThat(ana.getSincronizacionBrokerFecha()).isEqualTo(DESPUES);
        assertThat(procesador.procesar(evento(ProcesadorEventos.ACTUALIZACION_BROKER_RECHAZADA, DESPUES,
            ",\"versionDatos\":1,\"motivo\":\"Rechazado\""))).isEqualTo(Resultado.IGNORADO);
        assertThat(ana.getSincronizacionBrokerMotivo()).isNull();
    }

    @Test
    void rechazaConMotivoYUnaRespuestaAntiguaNoConfirmaLaCorreccion() {
        ana.iniciarSincronizacionBroker(Fixtures.AHORA);
        assertThat(procesador.procesar(evento(ProcesadorEventos.ACTUALIZACION_BROKER_RECHAZADA, DESPUES,
            ",\"versionDatos\":1,\"motivo\":\"Revisar identificación\""))).isEqualTo(Resultado.APLICADO);
        assertThat(ana.getSincronizacionBrokerEstado()).isEqualTo(EstadoSincronizacionBroker.RECHAZADO);
        assertThat(ana.getSincronizacionBrokerMotivo()).isEqualTo("Revisar identificación");
        ana.iniciarSincronizacionBroker(DESPUES);
        assertThat(procesador.procesar(evento(ProcesadorEventos.CUENTA_BROKER_ACTUALIZADA, DESPUES,
            ",\"versionDatos\":1"))).isEqualTo(Resultado.IGNORADO);
        assertThat(ana.getSincronizacionBrokerEstado()).isEqualTo(EstadoSincronizacionBroker.PENDIENTE);
        assertThat(procesador.procesar(evento(ProcesadorEventos.CUENTA_BROKER_ACTUALIZADA, DESPUES,
            ",\"versionDatos\":2"))).isEqualTo(Resultado.APLICADO);
    }

    @Test
    void laRespuestaRepetidaSeDeduplicaAntesDeBloquearElUsuario() {
        when(inbox.registrar(any(), anyString(), any())).thenReturn(0);
        assertThat(procesador.procesar(evento(ProcesadorEventos.CUENTA_BROKER_ACTUALIZADA, DESPUES,
            ",\"versionDatos\":1"))).isEqualTo(Resultado.REPETIDO);
        verify(usuarios, never()).bloquearIdentificacion(any());
    }

    @Test
    void lasRespuestasExigenVersionEnteraPositivaYMotivoCortoEnElRechazo() {
        for (String version : new String[] {"null", "0", "-1", "1.5", "\"1\"", "2147483648"}) {
            assertThatThrownBy(() -> procesador.procesar(evento(ProcesadorEventos.CUENTA_BROKER_ACTUALIZADA,
                DESPUES, ",\"versionDatos\":" + version))).isInstanceOf(EventoInvalidoException.class);
        }
        assertThatThrownBy(() -> procesador.procesar(evento(ProcesadorEventos.ACTUALIZACION_BROKER_RECHAZADA,
            DESPUES, ",\"versionDatos\":1"))).isInstanceOf(EventoInvalidoException.class);
        assertThatThrownBy(() -> procesador.procesar(evento(ProcesadorEventos.ACTUALIZACION_BROKER_RECHAZADA,
            DESPUES, ",\"versionDatos\":1,\"motivo\":\"" + "x".repeat(301) + "\"")))
            .isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void unaEntregaRepetidaNoHaceNada() {
        when(inbox.registrar(any(), anyString(), any())).thenReturn(0);

        assertThat(procesador.procesar(evento("UsuarioRestringido", DESPUES, ",\"motivo\":\"m\"")))
            .isEqualTo(Resultado.REPETIDO);
        verify(estados, never()).cambiar(any(), any(), any(), any());
    }

    @Test
    void restringirYLevantarCambianElEstadoSinActor() {
        assertThat(procesador.procesar(evento("UsuarioRestringido", DESPUES, ",\"motivo\":\"Volumen anómalo\"")))
            .isEqualTo(Resultado.APLICADO);
        verify(estados).cambiar(ana, EstadoUsuario.OPERACIONES_RESTRINGIDAS, "Volumen anómalo", null);

        ana.cambiarEstado(EstadoUsuario.OPERACIONES_RESTRINGIDAS, Fixtures.AHORA);
        assertThat(procesador.procesar(evento("RestriccionLevantada", DESPUES, ""))).isEqualTo(Resultado.APLICADO);
        verify(estados).cambiar(eq(ana), eq(EstadoUsuario.ACTIVO), eq("Restricción levantada"), isNull());
    }

    @Test
    void ignoraEventosViejosOConElUsuarioEnOtroEstado() {
        assertThat(procesador.procesar(evento("UsuarioRestringido", Fixtures.AHORA.minusSeconds(1),
            ",\"motivo\":\"m\"")))
            .isEqualTo(Resultado.IGNORADO);
        assertThat(procesador.procesar(evento("RestriccionLevantada", DESPUES, ""))).isEqualTo(Resultado.IGNORADO);
        ana.cambiarEstado(EstadoUsuario.INACTIVO, Fixtures.AHORA);
        assertThat(procesador.procesar(evento("UsuarioRestringido", DESPUES, ",\"motivo\":\"m\"")))
            .isEqualTo(Resultado.IGNORADO);
        verify(estados, never()).cambiar(any(), any(), any(), any());
    }

    @Test
    void sinMotivoElEventoEsInvalido() {
        assertThatThrownBy(() -> procesador.procesar(evento("UsuarioRestringido", DESPUES, "")))
            .isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void suscripcionActivadaYCanceladaProyectanElPremium() {
        Instant fin = DESPUES.plusSeconds(86_400);
        assertThat(procesador.procesar(evento("SuscripcionActivada", Fixtures.AHORA,
            ",\"periodoFin\":\"" + fin + "\""))).isEqualTo(Resultado.APLICADO);
        assertThat(perfil.getPremiumHasta()).isEqualTo(fin);
        verify(sesiones).invalidarAccesos(ana);

        assertThat(procesador.procesar(evento("SuscripcionCancelada", Fixtures.AHORA.plusSeconds(10),
            ",\"periodoFin\":\"" + fin + "\",\"cancelarAlFinal\":true"))).isEqualTo(Resultado.APLICADO);
        assertThat(perfil.esPremium(DESPUES)).isTrue();

        Instant cancelada = Fixtures.AHORA.plusSeconds(20);
        assertThat(procesador.procesar(evento("SuscripcionCancelada", cancelada,
            ",\"periodoFin\":\"" + fin + "\",\"cancelarAlFinal\":false"))).isEqualTo(Resultado.APLICADO);
        assertThat(perfil.getPremiumHasta()).isEqualTo(cancelada);
        assertThat(perfil.esPremium(DESPUES)).isFalse();

        assertThat(procesador.procesar(evento("SuscripcionActivada", Fixtures.AHORA,
            ",\"periodoFin\":\"" + fin + "\""))).as("más viejo que el último").isEqualTo(Resultado.IGNORADO);
    }

    @Test
    void cancelacionSinElBooleanoEsInvalida() {
        assertThatThrownBy(() -> procesador.procesar(evento("SuscripcionCancelada", DESPUES,
            ",\"periodoFin\":\"" + DESPUES + "\""))).isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void cuentaBrokerCreadaGuardaLaReferencia() {
        assertThat(procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"cuentaExternaId\":\"acc-123\",\"estado\":\"ACTIVE\""))).isEqualTo(Resultado.APLICADO);
        assertThat(perfil.getCuentaBrokerId()).isEqualTo("acc-123");
        assertThat(perfil.getCuentaBrokerEstado()).isEqualTo("ACTIVE");

        assertThat(procesador.procesar(evento("CuentaBrokerCreada", Fixtures.AHORA,
            ",\"cuentaExternaId\":\"acc-000\",\"estado\":\"SUBMITTED\""))).isEqualTo(Resultado.IGNORADO);
        assertThat(perfil.getCuentaBrokerEstado()).isEqualTo("ACTIVE");
    }

    @Test
    void cuentaBrokerRechazadaGuardaElMotivoYLosCampos() {
        assertThat(procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"cuentaExternaId\":null,\"estado\":\"REJECTED\",\"motivo\":\"state must contain only alphanumeric\""
                + ",\"campos\":[\"direccion.departamento\"],\"interno\":false")))
            .isEqualTo(Resultado.APLICADO);
        assertThat(perfil.getCuentaBrokerEstado()).isEqualTo("REJECTED");
        assertThat(perfil.getCuentaBrokerId()).isNull();
        assertThat(perfil.getCuentaBrokerMotivo()).startsWith("state must");
        assertThat(perfil.getCuentaBrokerCampos()).containsExactly("direccion.departamento");
        assertThat(perfil.isCuentaBrokerInterno()).isFalse();
        assertThat(perfil.puedeCorregirDatosBroker()).isTrue();

        // Luego Alpaca la abre: se limpia el rechazo.
        assertThat(procesador.procesar(evento("CuentaBrokerCreada", DESPUES.plusSeconds(60),
            ",\"cuentaExternaId\":\"acc-1\",\"estado\":\"SUBMITTED\""))).isEqualTo(Resultado.APLICADO);
        assertThat(perfil.getCuentaBrokerMotivo()).isNull();
        assertThat(perfil.getCuentaBrokerCampos()).isEmpty();
        assertThat(perfil.puedeCorregirDatosBroker()).isFalse();
    }

    @Test
    void cuentaBrokerRechazadaSinCamposEsInterna() {
        assertThat(procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"estado\":\"REJECTED\",\"motivo\":\"invalid agreement\",\"interno\":true")))
            .isEqualTo(Resultado.APLICADO);
        assertThat(perfil.isCuentaBrokerInterno()).isTrue();
        assertThat(perfil.getCuentaBrokerCampos()).isEmpty();
    }

    @Test
    void camposDelRechazoFueraDelContratoSonInvalidos() {
        assertThatThrownBy(() -> procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"estado\":\"REJECTED\",\"campos\":[\"<script>\"]"))).isInstanceOf(EventoInvalidoException.class);
        assertThatThrownBy(() -> procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"estado\":\"REJECTED\",\"campos\":\"nombre\""))).isInstanceOf(EventoInvalidoException.class);
        assertThatThrownBy(() -> procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"estado\":\"REJECTED\",\"campos\":[1]"))).isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void cuentaBrokerFueraDelContratoEsInvalida() {
        assertThatThrownBy(() -> procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"cuentaExternaId\":\"acc\",\"estado\":\"active\""))).isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void sinPerfilOConTipoDesconocidoSeIgnora() {
        when(perfiles.findById(ana.getId())).thenReturn(Optional.empty());

        assertThat(procesador.procesar(evento("CuentaBrokerCreada", DESPUES,
            ",\"cuentaExternaId\":\"acc\",\"estado\":\"ACTIVE\""))).isEqualTo(Resultado.IGNORADO);
        assertThat(procesador.procesar(evento("SuscripcionActivada", DESPUES, ",\"periodoFin\":\"" + DESPUES + "\"")))
            .isEqualTo(Resultado.IGNORADO);
        assertThat(procesador.procesar(evento("OrdenEjecutada", DESPUES, ""))).isEqualTo(Resultado.IGNORADO);
    }
}
