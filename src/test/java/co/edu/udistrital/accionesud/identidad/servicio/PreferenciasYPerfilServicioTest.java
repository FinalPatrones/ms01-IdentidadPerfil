package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.EventoNotificable;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrdenPortafolio;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaOperacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaVisualizacion;
import co.edu.udistrital.accionesud.identidad.dominio.TipoOrden;
import co.edu.udistrital.accionesud.identidad.dominio.TipoVista;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaNotificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaOperacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PreferenciaVisualizacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.PerfilServicio.VistaUsuario;
import co.edu.udistrital.accionesud.identidad.servicio.PreferenciasServicio.PreferenciasNotificacion;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PreferenciasYPerfilServicioTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private PerfilRepositorio perfiles;
    private PreferenciaNotificacionRepositorio notificaciones;
    private PreferenciaVisualizacionRepositorio visualizaciones;
    private PreferenciaOperacionRepositorio operaciones;
    private OutboxRepositorio outbox;
    private PreferenciasServicio preferencias;
    private PerfilServicio perfilServicio;
    private Usuario ana;
    private Perfil perfil;

    @BeforeEach
    void preparar() {
        UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        notificaciones = mock(PreferenciaNotificacionRepositorio.class);
        visualizaciones = mock(PreferenciaVisualizacionRepositorio.class);
        operaciones = mock(PreferenciaOperacionRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        Clock reloj = Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC);
        preferencias = new PreferenciasServicio(usuarios, perfiles, notificaciones, visualizaciones, operaciones,
            outbox, new FabricaEventos(json), reloj);
        perfilServicio = new PerfilServicio(usuarios, perfiles, preferencias, reloj);
        ana = Fixtures.usuario("hash");
        perfil = new Perfil(ana.getId(), NivelExperiencia.PRINCIPIANTE, Set.of("NASDAQ"), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(perfiles.findById(ana.getId())).thenReturn(Optional.of(perfil));
    }

    private JsonNode eventoPublicado() {
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox, atLeastOnce()).save(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo("PreferenciasActualizadas");
        return json.readTree(evento.getValue().getPayload());
    }

    @Test
    void sinPersonalizarRigenLasPredeterminadas() {
        PreferenciasNotificacion resultado = preferencias.notificaciones(ana.getId());

        assertThat(resultado.personalizadas()).isFalse();
        assertThat(resultado.porEvento()).hasSize(EventoNotificable.values().length)
            .allSatisfy((evento, canales) -> assertThat(canales).containsExactly(CanalNotificacion.EMAIL));
    }

    @Test
    void reemplazarGuardaLasFilasMarcaPersonalizadasYPublicaLaFotoCompleta() {
        Map<EventoNotificable, Set<CanalNotificacion>> elegidas = new EnumMap<>(EventoNotificable.class);
        elegidas.put(EventoNotificable.ORDEN_EJECUTADA, EnumSet.of(CanalNotificacion.EMAIL,
            CanalNotificacion.WHATSAPP));
        elegidas.put(EventoNotificable.ALERTA_PRECIO, EnumSet.noneOf(CanalNotificacion.class));

        PreferenciasNotificacion resultado = preferencias.reemplazarNotificaciones(ana.getId(), elegidas);

        verify(notificaciones).borrarDeUsuario(ana.getId());
        verify(notificaciones).saveAll(anyList());
        assertThat(ana.isNotificacionesPersonalizadas()).isTrue();
        assertThat(resultado.porEvento().get(EventoNotificable.ORDEN_EJECUTADA))
            .containsExactlyInAnyOrder(CanalNotificacion.EMAIL, CanalNotificacion.WHATSAPP);
        assertThat(resultado.porEvento().get(EventoNotificable.RESUMEN_DIARIO)).isEmpty();
        JsonNode evento = eventoPublicado();
        assertThat(evento.path("usuarioId").stringValue()).isEqualTo(ana.getId().toString());
        assertThat(evento.path("notificaciones")).hasSize(EventoNotificable.values().length);
        assertThat(evento.path("interesesSector").get(0).stringValue()).isEqualTo("TECNOLOGIA");
    }

    @Test
    void lasPersonalizadasSeLeenDeLasFilas() {
        ana.marcarNotificacionesPersonalizadas(Fixtures.AHORA);
        when(notificaciones.deUsuario(ana.getId())).thenReturn(List.of(
            new PreferenciaNotificacion(ana.getId(), EventoNotificable.SALDO_ACTUALIZADO, CanalNotificacion.SMS)));

        PreferenciasNotificacion resultado = preferencias.notificaciones(ana.getId());

        assertThat(resultado.personalizadas()).isTrue();
        assertThat(resultado.porEvento().get(EventoNotificable.SALDO_ACTUALIZADO)).containsExactly(
            CanalNotificacion.SMS);
        assertThat(resultado.porEvento().get(EventoNotificable.ORDEN_EJECUTADA)).isEmpty();
    }

    @Test
    void visualizacionPredeterminadaYCoherencia() {
        assertThat(preferencias.visualizacion(ana.getId())).isEqualTo(PreferenciaVisualizacion.Valores.PREDETERMINADOS);

        assertThatThrownBy(() -> preferencias.reemplazarVisualizacion(ana.getId(),
            new PreferenciaVisualizacion.Valores(TipoVista.LISTA, OrdenPortafolio.VALOR, true, null)))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("umbralPesoPct"));
        assertThatThrownBy(() -> preferencias.reemplazarVisualizacion(ana.getId(),
            new PreferenciaVisualizacion.Valores(TipoVista.LISTA, OrdenPortafolio.VALOR, false, BigDecimal.ONE)))
            .isInstanceOf(DatosRegistroInvalidosException.class);

        PreferenciaVisualizacion.Valores valores =
            new PreferenciaVisualizacion.Valores(TipoVista.LISTA, OrdenPortafolio.VALOR, true, new BigDecimal("2.5"));
        assertThat(preferencias.reemplazarVisualizacion(ana.getId(), valores)).isEqualTo(valores);
        verify(visualizaciones).save(any());
    }

    @Test
    void operacionesPredeterminadasYReglas() {
        assertThat(preferencias.operaciones(ana.getId())).isEqualTo(PreferenciaOperacion.Valores.PREDETERMINADOS);

        assertThatThrownBy(() -> preferencias.reemplazarOperaciones(ana.getId(),
            new PreferenciaOperacion.Valores(TipoOrden.LIMITE, null, true, null)))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> preferencias.reemplazarOperaciones(ana.getId(),
            new PreferenciaOperacion.Valores(TipoOrden.LIMITE, null, false, BigDecimal.TEN)))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> preferencias.reemplazarOperaciones(ana.getId(),
            new PreferenciaOperacion.Valores(TipoOrden.LIMITE, BigDecimal.TEN, true, new BigDecimal("11"))))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsEntry("umbralDobleAutUsd",
                    "no puede superar el límite diario"));

        PreferenciaOperacion.Valores valores =
            new PreferenciaOperacion.Valores(TipoOrden.STOP, new BigDecimal("5000"), true, new BigDecimal("1000"));
        assertThat(preferencias.reemplazarOperaciones(ana.getId(), valores)).isEqualTo(valores);
        verify(operaciones).save(any());
    }

    @Test
    void unUsuarioInexistenteEs404() {
        UUID otro = UUID.randomUUID();
        assertThatThrownBy(() -> preferencias.operaciones(otro)).isInstanceOf(UsuarioNoEncontradoException.class);
        assertThatThrownBy(() -> perfilServicio.obtener(otro)).isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void perfilConsultaCambiaElNivelYReemplazaIntereses() {
        VistaUsuario vista = perfilServicio.obtener(ana.getId());
        assertThat(vista.perfil()).isSameAs(perfil);
        assertThat(vista.premium()).isFalse();

        assertThat(perfilServicio.cambiarNivel(ana.getId(), NivelExperiencia.AVANZADO).perfil().getNivel())
            .isEqualTo(NivelExperiencia.AVANZADO);
        assertThat(eventoPublicado().path("nivelExperiencia").stringValue()).isEqualTo("AVANZADO");
        assertThat(perfilServicio.intereses(ana.getId())).isSameAs(perfil);

        perfilServicio.reemplazarIntereses(ana.getId(), Set.of("NYSE"), Set.of("SALUD", "ENERGIA"));
        assertThat(perfil.getInteresesMercado()).containsExactly("NYSE");
        assertThat(perfil.getInteresesSector()).containsExactly("ENERGIA", "SALUD");
        assertThat(eventoPublicado().path("interesesMercado").get(0).stringValue()).isEqualTo("NYSE");
    }

    @Test
    void unUsuarioInternoNoTienePerfil() {
        when(perfiles.findById(ana.getId())).thenReturn(Optional.empty());

        assertThat(perfilServicio.obtener(ana.getId()).premium()).isFalse();
        assertThatThrownBy(() -> perfilServicio.cambiarNivel(ana.getId(), NivelExperiencia.AVANZADO))
            .isInstanceOf(PerfilNoDisponibleException.class);
        assertThatThrownBy(() -> perfilServicio.intereses(ana.getId())).isInstanceOf(PerfilNoDisponibleException.class);
        assertThatThrownBy(() -> perfilServicio.reemplazarIntereses(ana.getId(), Set.of(), Set.of("X")))
            .isInstanceOf(PerfilNoDisponibleException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void quitarUnCanalPublicaLaFotoSoloSiCambioAlgo() {
        when(notificaciones.borrarCanalDeUsuario(ana.getId(), CanalNotificacion.TELEGRAM)).thenReturn(2, 0);
        when(notificaciones.deUsuario(ana.getId())).thenReturn(List.of());

        preferencias.quitarCanal(ana.getId(), CanalNotificacion.TELEGRAM);
        verify(outbox).save(any(EventoOutbox.class));

        preferencias.quitarCanal(ana.getId(), CanalNotificacion.TELEGRAM);
        verify(outbox).save(any(EventoOutbox.class));
    }
}
