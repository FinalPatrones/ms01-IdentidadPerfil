package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.VerificacionContactoServicio.Verificacion;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class VerificacionContactoServicioTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private UsuarioRepositorio usuarios;
    private OutboxRepositorio outbox;
    private CodigosMfa codigos;
    private AlmacenMfa almacen;
    private EnvioMfa envio;
    private VerificacionContactoServicio servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        almacen = mock(AlmacenMfa.class);
        envio = mock(EnvioMfa.class);
        servicio = new VerificacionContactoServicio(usuarios, outbox, new FabricaEventos(json), codigos, almacen,
            envio, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC), Fixtures.propiedades("pimienta", "whatsapp"),
            Fixtures.propiedadesRegistro());
        ana = Fixtures.usuarioPendiente("hash");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(ana));
        when(almacen.registrarEnvio(any(), any())).thenReturn(1L);
    }

    @Test
    void iniciarGuardaElHashYEnviaElMismoCodigo() {
        AtomicReference<String> enviado = new AtomicReference<>();
        doAnswer(i -> {
            enviado.set(i.getArgument(1));
            return null;
        }).when(envio).enviarCodigo(eq(Fixtures.TELEFONO), anyString());

        Verificacion verificacion = servicio.iniciar(ana);

        assertThat(verificacion).isEqualTo(new Verificacion("whatsapp", "+57******4567", 300, true));
        verify(almacen).guardar(ana.getId(), codigos.hash(ana.getId(), enviado.get()), Duration.ofMinutes(5));
        verify(almacen).registrarEnvio(ana.getId(), Duration.ofMinutes(15));
    }

    @Test
    void porCorreoVerificaLaDireccionDelUsuario() {
        VerificacionContactoServicio porCorreo = new VerificacionContactoServicio(usuarios, outbox,
            new FabricaEventos(json), codigos, almacen, envio, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC),
            Fixtures.propiedades("pimienta", "correo"), Fixtures.propiedadesRegistro());

        Verificacion verificacion = porCorreo.iniciar(ana);

        assertThat(verificacion).isEqualTo(new Verificacion("correo", "an***@ejemplo.com", 300, true));
        verify(envio).enviarCodigo(eq(ana.getCorreo()), anyString());
    }

    @Test
    void siMs08FallaAlRegistrarLaCuentaQuedaYSeInformaNoEnviado() {
        doThrow(new EnvioMfaException("caído", null)).when(envio).enviarCodigo(anyString(), anyString());

        assertThat(servicio.iniciar(ana).enviado()).isFalse();
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void reenviarAUnaCuentaPendienteEnviaOtroCodigo() {
        assertThat(servicio.reenviar(" ANA@ejemplo.com")).hasValueSatisfying(v -> assertThat(v.enviado()).isTrue());
        verify(envio).enviarCodigo(eq(Fixtures.TELEFONO), anyString());
    }

    @Test
    void reenviarNoHaceNadaSiElCorreoNoExisteOYaEstaActivo() {
        assertThat(servicio.reenviar("nadie@ejemplo.com")).isEmpty();
        ana.activar(Fixtures.AHORA);
        assertThat(servicio.reenviar("ana@ejemplo.com")).isEmpty();
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void reenviarRespetaElLimiteDeEnvios() {
        when(almacen.registrarEnvio(any(), any())).thenReturn(6L);

        assertThatThrownBy(() -> servicio.reenviar("ana@ejemplo.com")).isInstanceOf(EnviosAgotadosException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void codigoCorrectoActivaLaCuentaYDejaUsuarioRegistradoEnElOutbox() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));

        Usuario activo = servicio.verificar("ana@ejemplo.com", "654321");

        assertThat(activo.getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        verify(usuarios).save(ana);
        verify(almacen).eliminar(ana.getId());
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        EventoOutbox guardado = evento.getValue();
        assertThat(guardado.getTipoEvento()).isEqualTo("UsuarioRegistrado");
        assertThat(guardado.getAgregadoTipo()).isEqualTo("Usuario");
        assertThat(guardado.getAgregadoId()).isEqualTo(ana.getId());
        assertThat(guardado.getPublicadoEn()).isNull();

        JsonNode payload = json.readTree(guardado.getPayload());
        assertThat(payload.get("eventId").asString()).isEqualTo(guardado.getId().toString());
        assertThat(payload.get("version").asInt()).isEqualTo(1);
        assertThat(payload.get("productor").asString()).isEqualTo("ms01");
        assertThat(payload.get("ocurridoEn").asString()).isEqualTo(Fixtures.AHORA.toString());
        assertThat(payload.get("usuarioId").asString()).isEqualTo(ana.getId().toString());
        assertThat(payload.get("correo").asString()).isEqualTo("ana@ejemplo.com");
        assertThat(payload.get("telefono").asString()).isEqualTo(Fixtures.TELEFONO);
        assertThat(payload.get("roles").get(0).asString()).isEqualTo("INVERSIONISTA");
        assertThat(guardado.getPayload()).doesNotContain("contrasena").doesNotContain("hash")
            .doesNotContain(Fixtures.DOCUMENTO).doesNotContain("fechaNacimiento");
    }

    @Test
    void codigoIncorrectoInformaLosIntentosYNoActiva() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(1L);

        assertThatThrownBy(() -> servicio.verificar("ana@ejemplo.com", "000000"))
            .isInstanceOfSatisfying(CodigoMfaInvalidoException.class,
                e -> assertThat(e.getIntentosRestantes()).isEqualTo(4));
        assertThat(ana.pendienteDeVerificacion()).isTrue();
        verify(outbox, never()).save(any());
    }

    @Test
    void alAgotarLosIntentosSeInvalidaElCodigo() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(5L);

        assertThatThrownBy(() -> servicio.verificar("ana@ejemplo.com", "000000"))
            .isInstanceOf(IntentosMfaAgotadosException.class);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void sinCodigoVigenteOCuentaYaActivaEsVencido() {
        assertThatThrownBy(() -> servicio.verificar("ana@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        ana.activar(Fixtures.AHORA);
        assertThatThrownBy(() -> servicio.verificar("ana@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void activarSinCodigoActivaLaCuentaPendienteYPublicaElRegistro() {
        servicio.activarSinCodigo(ana);

        assertThat(ana.getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        verify(almacen).eliminar(ana.getId());
        verify(usuarios).save(ana);
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(VerificacionContactoServicio.EVENTO_USUARIO_REGISTRADO);
    }

    @Test
    void activarSinCodigoNoTocaUnaCuentaYaActiva() {
        Usuario activa = Fixtures.usuario("hash");

        servicio.activarSinCodigo(activa);

        verifyNoInteractions(outbox, almacen);
    }
}
