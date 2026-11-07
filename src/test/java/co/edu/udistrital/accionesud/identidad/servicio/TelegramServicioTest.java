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
import co.edu.udistrital.accionesud.identidad.PropiedadesTelegram;
import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.UsuarioTelegram;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioTelegramRepositorio;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class TelegramServicioTest {

    private static final UUID ANA = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OTRO = UUID.fromString("99999999-2222-3333-4444-555555555555");
    private static final String CHAT = "987654321";
    private static final PropiedadesTelegram ENCENDIDO =
        new PropiedadesTelegram(true, "AccionesUDbot", Duration.ofMinutes(10));

    private UsuarioTelegramRepositorio vinculos;
    private UsuarioRepositorio usuarios;
    private PreferenciasServicio preferencias;
    private StringRedisTemplate redis;
    private ValueOperations<String, String> valores;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        vinculos = mock(UsuarioTelegramRepositorio.class);
        usuarios = mock(UsuarioRepositorio.class);
        preferencias = mock(PreferenciasServicio.class);
        redis = mock(StringRedisTemplate.class);
        valores = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valores);
        when(usuarios.existsById(ANA)).thenReturn(true);
    }

    private TelegramServicio servicio(PropiedadesTelegram propiedades) {
        return new TelegramServicio(propiedades, vinculos, usuarios, preferencias, redis,
            Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
    }

    @Test
    void disponibleExigeInterruptorYBot() {
        assertThat(servicio(ENCENDIDO).disponible()).isTrue();
        assertThat(servicio(new PropiedadesTelegram(false, "bot", Duration.ofMinutes(1))).disponible()).isFalse();
        assertThat(servicio(new PropiedadesTelegram(true, "", Duration.ofMinutes(1))).disponible()).isFalse();
        assertThat(servicio(new PropiedadesTelegram(true, null, Duration.ofMinutes(1))).disponible()).isFalse();
    }

    @Test
    void elEnlaceLlevaElTokenYEnRedisSoloQuedaSuHash() {
        var enlace = servicio(ENCENDIDO).generarEnlace(ANA);

        assertThat(enlace.expiraEnSegundos()).isEqualTo(600);
        URI uri = URI.create(enlace.enlace());
        assertThat(uri.getHost()).isEqualTo("t.me");
        assertThat(uri.getPath()).isEqualTo("/AccionesUDbot");
        String token = uri.getQuery().substring("start=".length());
        assertThat(token).matches("[A-Za-z0-9_-]{32}");

        ArgumentCaptor<String> llave = ArgumentCaptor.forClass(String.class);
        verify(valores).set(llave.capture(), eq(ANA.toString()), eq(Duration.ofMinutes(10)));
        assertThat(llave.getValue()).startsWith(TelegramServicio.PREFIJO_VINCULO).doesNotContain(token);
    }

    @Test
    void dosEnlacesTienenTokensDistintos() {
        TelegramServicio telegram = servicio(ENCENDIDO);
        assertThat(telegram.generarEnlace(ANA).enlace()).isNotEqualTo(telegram.generarEnlace(ANA).enlace());
    }

    @Test
    void apagadoNoGeneraNiVinculaNiEntregaElChat() {
        TelegramServicio apagado = servicio(new PropiedadesTelegram(false, "bot", Duration.ofMinutes(1)));
        assertThatThrownBy(() -> apagado.generarEnlace(ANA)).isInstanceOf(TelegramNoDisponibleException.class);
        assertThatThrownBy(() -> apagado.vincular("token", CHAT)).isInstanceOf(TelegramNoDisponibleException.class);
        assertThatThrownBy(() -> apagado.chatDe(ANA)).isInstanceOf(TelegramNoDisponibleException.class);
        assertThat(apagado.estado(ANA).activo()).isFalse();
        assertThat(apagado.estado(ANA).vinculado()).isFalse();
    }

    @Test
    void vincularGuardaElChatYConsumeElToken() {
        when(valores.getAndDelete(any())).thenReturn(ANA.toString());
        when(vinculos.findByChatId(CHAT)).thenReturn(Optional.empty());

        servicio(ENCENDIDO).vincular("token-de-un-solo-uso", CHAT);

        ArgumentCaptor<UsuarioTelegram> guardado = ArgumentCaptor.forClass(UsuarioTelegram.class);
        verify(vinculos).save(guardado.capture());
        assertThat(guardado.getValue().getUsuarioId()).isEqualTo(ANA);
        assertThat(guardado.getValue().getChatId()).isEqualTo(CHAT);
        assertThat(guardado.getValue().getVinculadoEn()).isEqualTo(Fixtures.AHORA);
    }

    @Test
    void vincularOtraVezElMismoChatEsIdempotente() {
        when(valores.getAndDelete(any())).thenReturn(ANA.toString());
        when(vinculos.findByChatId(CHAT)).thenReturn(Optional.of(new UsuarioTelegram(ANA, CHAT, Fixtures.AHORA)));

        servicio(ENCENDIDO).vincular("token", CHAT);

        verify(vinculos).save(any());
    }

    @Test
    void tokenUsadoOVencidoSeRechaza() {
        when(valores.getAndDelete(any())).thenReturn(null);
        assertThatThrownBy(() -> servicio(ENCENDIDO).vincular("token", CHAT))
            .isInstanceOf(EnlaceTelegramInvalidoException.class);
        verify(vinculos, never()).save(any());
    }

    @Test
    void tokenDeUnUsuarioQueYaNoExisteSeRechaza() {
        when(valores.getAndDelete(any())).thenReturn(OTRO.toString());
        when(usuarios.existsById(OTRO)).thenReturn(false);
        assertThatThrownBy(() -> servicio(ENCENDIDO).vincular("token", CHAT))
            .isInstanceOf(EnlaceTelegramInvalidoException.class);
    }

    @Test
    void unChatVinculadoAOtroUsuarioSeRechaza() {
        when(valores.getAndDelete(any())).thenReturn(ANA.toString());
        when(vinculos.findByChatId(CHAT)).thenReturn(Optional.of(new UsuarioTelegram(OTRO, CHAT, Fixtures.AHORA)));

        assertThatThrownBy(() -> servicio(ENCENDIDO).vincular("token", CHAT))
            .isInstanceOf(ChatTelegramOcupadoException.class);
        verify(vinculos, never()).save(any());
    }

    @Test
    void desvincularQuitaElCanalDeLasPreferencias() {
        when(vinculos.existsById(ANA)).thenReturn(true);
        servicio(ENCENDIDO).desvincular(ANA);
        verify(vinculos).deleteById(ANA);
        verify(preferencias).quitarCanal(ANA, CanalNotificacion.TELEGRAM);
    }

    @Test
    void desvincularSinVinculoNoHaceNada() {
        servicio(ENCENDIDO).desvincular(ANA);
        verify(vinculos, never()).deleteById(any());
        verify(preferencias, never()).quitarCanal(any(), any());
    }

    @Test
    void chatDeDevuelveElVinculoOFalla() {
        when(vinculos.findById(ANA)).thenReturn(Optional.of(new UsuarioTelegram(ANA, CHAT, Fixtures.AHORA)));
        assertThat(servicio(ENCENDIDO).chatDe(ANA)).isEqualTo(CHAT);
        assertThatThrownBy(() -> servicio(ENCENDIDO).chatDe(OTRO)).isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void elegirTelegramExigeVinculo() {
        TelegramServicio telegram = servicio(ENCENDIDO);
        assertThatThrownBy(() -> telegram.validarSeleccion(ANA, EnumSet.of(CanalNotificacion.TELEGRAM)))
            .isInstanceOf(DatosRegistroInvalidosException.class);

        telegram.validarSeleccion(ANA, EnumSet.of(CanalNotificacion.EMAIL));
        when(vinculos.existsById(ANA)).thenReturn(true);
        telegram.validarSeleccion(ANA, EnumSet.of(CanalNotificacion.TELEGRAM));
    }
}
