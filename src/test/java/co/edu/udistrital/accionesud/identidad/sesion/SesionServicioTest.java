package co.edu.udistrital.accionesud.identidad.sesion;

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
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.RefreshToken;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.RefreshTokenRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio.SesionEmitida;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class SesionServicioTest {

    private static final TokenAcceso ACCESO = new TokenAcceso("jwt", "Bearer", 900);

    private RefreshTokenRepositorio refreshTokens;
    private UsuarioRepositorio usuarios;
    private PerfilRepositorio perfiles;
    private EmisorTokens emisor;
    private ListaRevocacion revocacion;
    private SesionServicio servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        refreshTokens = mock(RefreshTokenRepositorio.class);
        usuarios = mock(UsuarioRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        emisor = mock(EmisorTokens.class);
        revocacion = mock(ListaRevocacion.class);
        when(refreshTokens.save(any())).thenAnswer(i -> i.getArgument(0));
        when(emisor.emitir(any(), eq(false))).thenReturn(ACCESO);
        when(emisor.getDuracion()).thenReturn(Duration.ofMinutes(15));
        servicio = new SesionServicio(refreshTokens, usuarios, perfiles, emisor, revocacion,
            Fixtures.propiedadesSesion(), Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
        ana = Fixtures.usuario("hash");
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
    }

    @AfterEach
    void limpiar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void iniciarGuardaSoloElHashDelRefreshYEmiteElAcceso() {
        SesionEmitida sesion = servicio.iniciar(ana);

        ArgumentCaptor<RefreshToken> guardado = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(guardado.capture());
        assertThat(sesion.acceso()).isEqualTo(ACCESO);
        assertThat(sesion.refresh()).hasSizeGreaterThan(40);
        assertThat(sesion.duracionRefresh()).isEqualTo(Duration.ofDays(7));
        assertThat(guardado.getValue().getUsuarioId()).isEqualTo(ana.getId());
        assertThat(guardado.getValue().getExpiraEn()).isEqualTo(Fixtures.AHORA.plus(Duration.ofDays(7)));
        assertThat(sesion.toString()).doesNotContain(sesion.refresh());
    }

    @Test
    void elPremiumSaleDelPerfil() {
        Perfil perfil = new Perfil(ana.getId(), NivelExperiencia.AVANZADO, Set.of(), Set.of("TECNOLOGIA"),
            Fixtures.AHORA);
        perfil.aplicarPremium(Fixtures.AHORA.plusSeconds(3600), Fixtures.AHORA, Fixtures.AHORA);
        when(perfiles.findById(ana.getId())).thenReturn(Optional.of(perfil));
        when(emisor.emitir(ana, true)).thenReturn(ACCESO);

        assertThat(servicio.iniciar(ana).acceso()).isEqualTo(ACCESO);
        verify(emisor).emitir(ana, true);
    }

    @Test
    void refrescarRotaElTokenYEncadenaElNuevo() {
        RefreshToken actual = new RefreshToken(ana.getId(), SesionServicio.hash("viejo"), Fixtures.AHORA,
            Fixtures.AHORA.plusSeconds(60));
        when(refreshTokens.buscarParaRotar(SesionServicio.hash("viejo"))).thenReturn(Optional.of(actual));

        SesionEmitida sesion = servicio.refrescar("viejo");

        assertThat(sesion.refresh()).isNotEqualTo("viejo");
        assertThat(actual.fueRotado()).isTrue();
        assertThat(actual.vigente(Fixtures.AHORA)).isFalse();
        assertThat(sesion.acceso()).isEqualTo(ACCESO);
    }

    @Test
    void refrescarSinTokenONoEncontradoEs401() {
        assertThatThrownBy(() -> servicio.refrescar(null)).isInstanceOf(SesionInvalidaException.class);
        assertThatThrownBy(() -> servicio.refrescar(" ")).isInstanceOf(SesionInvalidaException.class);
        assertThatThrownBy(() -> servicio.refrescar("desconocido")).isInstanceOf(SesionInvalidaException.class);
    }

    @Test
    void refrescarUnTokenVencidoORevocadoEs401() {
        RefreshToken vencido = new RefreshToken(ana.getId(), "h1", Fixtures.AHORA.minusSeconds(120),
            Fixtures.AHORA.minusSeconds(1));
        when(refreshTokens.buscarParaRotar(SesionServicio.hash("vencido"))).thenReturn(Optional.of(vencido));
        RefreshToken revocado = new RefreshToken(ana.getId(), "h2", Fixtures.AHORA, Fixtures.AHORA.plusSeconds(60));
        revocado.revocar(Fixtures.AHORA);
        when(refreshTokens.buscarParaRotar(SesionServicio.hash("revocado"))).thenReturn(Optional.of(revocado));

        assertThatThrownBy(() -> servicio.refrescar("vencido")).isInstanceOf(SesionInvalidaException.class);
        assertThatThrownBy(() -> servicio.refrescar("revocado")).isInstanceOf(SesionInvalidaException.class);
        verify(refreshTokens, never()).revocarTodos(any(), any());
    }

    @Test
    void unaCuentaInactivaNoRefresca() {
        ana.cambiarEstado(EstadoUsuario.INACTIVO, Fixtures.AHORA);
        RefreshToken actual = new RefreshToken(ana.getId(), "h", Fixtures.AHORA, Fixtures.AHORA.plusSeconds(60));
        when(refreshTokens.buscarParaRotar(SesionServicio.hash("valor"))).thenReturn(Optional.of(actual));

        assertThatThrownBy(() -> servicio.refrescar("valor")).isInstanceOf(SesionInvalidaException.class);
        assertThat(actual.fueRotado()).isFalse();
    }

    @Test
    void reusarUnTokenRotadoRevocaTodasLasSesiones() {
        RefreshToken rotado = new RefreshToken(ana.getId(), "h", Fixtures.AHORA, Fixtures.AHORA.plusSeconds(60));
        rotado.rotar(UUID.randomUUID(), Fixtures.AHORA);
        when(refreshTokens.buscarParaRotar(SesionServicio.hash("robado"))).thenReturn(Optional.of(rotado));

        assertThatThrownBy(() -> servicio.refrescar("robado")).isInstanceOf(SesionInvalidaException.class);

        verify(refreshTokens).revocarTodos(ana.getId(), Fixtures.AHORA);
        assertThat(ana.getVersionSesion()).isEqualTo(1);
        verify(revocacion).fijarVersionMinima(ana.getId(), 1, Duration.ofMinutes(15));
    }

    @Test
    void cerrarRevocaElAccessTokenYElRefreshDelMismoUsuario() {
        Jwt acceso = Jwt.withTokenValue("t").header("alg", "RS256").subject(ana.getId().toString()).jti("jti-1")
            .issuedAt(Fixtures.AHORA).expiresAt(Fixtures.AHORA.plusSeconds(600)).build();
        RefreshToken propio = new RefreshToken(ana.getId(), "h", Fixtures.AHORA, Fixtures.AHORA.plusSeconds(60));
        when(refreshTokens.buscarPorHash(SesionServicio.hash("propio"))).thenReturn(Optional.of(propio));

        servicio.cerrar(acceso, "propio");

        verify(revocacion).revocarToken("jti-1", Duration.ofSeconds(600));
        assertThat(propio.getRevocadoEn()).isEqualTo(Fixtures.AHORA);
    }

    @Test
    void cerrarNoTocaElRefreshDeOtroUsuarioNiFallaSinCookie() {
        Jwt acceso = Jwt.withTokenValue("t").header("alg", "RS256").subject(ana.getId().toString()).jti("jti-2")
            .issuedAt(Fixtures.AHORA).expiresAt(Fixtures.AHORA.plusSeconds(60)).build();
        RefreshToken ajeno = new RefreshToken(UUID.randomUUID(), "h", Fixtures.AHORA,
            Fixtures.AHORA.plusSeconds(60));
        when(refreshTokens.buscarPorHash(SesionServicio.hash("ajeno"))).thenReturn(Optional.of(ajeno));

        servicio.cerrar(acceso, "ajeno");
        servicio.cerrar(acceso, null);

        assertThat(ajeno.getRevocadoEn()).isNull();
        verify(refreshTokens, never()).save(ajeno);
    }

    @Test
    void laVersionSePublicaEnDb05SoloAlConfirmarLaTransaccion() {
        TransactionSynchronizationManager.initSynchronization();

        servicio.invalidarAccesos(ana);

        verify(revocacion, never()).fijarVersionMinima(any(), anyInt(), any());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(revocacion).fijarVersionMinima(ana.getId(), 1, Duration.ofMinutes(15));
        verify(usuarios).save(ana);
    }

    @Test
    void elHashEsSha256Hexadecimal() {
        assertThat(SesionServicio.hash("abc"))
            .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
