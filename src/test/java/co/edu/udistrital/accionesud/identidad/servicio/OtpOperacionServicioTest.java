package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import co.edu.udistrital.accionesud.identidad.dominio.OperacionSensible;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.AutenticacionServicio.DesafioMfa;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import co.edu.udistrital.accionesud.identidad.sesion.LimitesAcceso;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class OtpOperacionServicioTest {

    private static final String REFERENCIA = "USD:150.00";

    private UsuarioRepositorio usuarios;
    private CodigosMfa codigos;
    private AlmacenMfa depositos;
    private AlmacenMfa retiros;
    private EnvioMfa envio;
    private LimitesAcceso limites;
    private OtpOperacionServicio servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        depositos = mock(AlmacenMfa.class);
        retiros = mock(AlmacenMfa.class);
        envio = mock(EnvioMfa.class);
        limites = mock(LimitesAcceso.class);
        servicio = new OtpOperacionServicio(usuarios, codigos,
            Map.of(OperacionSensible.DEPOSITO, depositos, OperacionSensible.RETIRO, retiros), envio, limites,
            Fixtures.propiedades("pimienta", "correo"), Fixtures.propiedadesRegistro());
        ana = Fixtures.usuario("hash");
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
    }

    private String hashDe(String codigo, OperacionSensible operacion, String referencia) {
        return codigos.hash(ana.getId(), codigo, OtpOperacionServicio.contexto(operacion, referencia));
    }

    @Test
    void solicitarEnviaElCodigoYGuardaSoloSuHashAtadoALaOperacion() {
        AtomicReference<String> enviado = new AtomicReference<>();
        doAnswer(i -> {
            enviado.set(i.getArgument(1));
            return null;
        }).when(envio).enviarCodigo(eq("ana@ejemplo.com"), anyString());
        when(retiros.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(1L);

        DesafioMfa desafio = servicio.solicitar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA);

        assertThat(desafio).isEqualTo(new DesafioMfa("correo", "an***@ejemplo.com", 300));
        assertThat(enviado.get()).matches("\\d{6}");
        verify(limites).esperarEntreEnvios("otp:retiro", ana.getId().toString());
        verify(retiros).guardar(ana.getId(), hashDe(enviado.get(), OperacionSensible.RETIRO, REFERENCIA),
            Duration.ofMinutes(5));
        verify(depositos, never()).guardar(eq(ana.getId()), anyString(), eq(Duration.ofMinutes(5)));
    }

    @Test
    void solicitarRespetaLaEsperaYLaVentanaDeEnvios() {
        doThrow(new DemasiadosIntentosException("espere", Duration.ofSeconds(40)))
            .when(limites).esperarEntreEnvios("otp:deposito", ana.getId().toString());
        assertThatThrownBy(() -> servicio.solicitar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA))
            .isInstanceOf(DemasiadosIntentosException.class);

        when(retiros.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(6L);
        assertThatThrownBy(() -> servicio.solicitar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA))
            .isInstanceOf(EnviosAgotadosException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void siMs08FallaElCodigoSeBorra() {
        when(retiros.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(1L);
        doThrow(new EnvioMfaException("caído", null)).when(envio).enviarCodigo(anyString(), anyString());

        assertThatThrownBy(() -> servicio.solicitar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA))
            .isInstanceOf(EnvioMfaException.class);
        verify(retiros).eliminar(ana.getId());
    }

    @Test
    void soloUnaCuentaActivaPuedePedirOValidarCodigos() {
        UUID nadie = UUID.randomUUID();
        assertThatThrownBy(() -> servicio.solicitar(nadie, OperacionSensible.RETIRO, REFERENCIA))
            .isInstanceOf(UsuarioNoEncontradoException.class);

        ana.cambiarEstado(EstadoUsuario.OPERACIONES_RESTRINGIDAS, Fixtures.AHORA);
        assertThatThrownBy(() -> servicio.solicitar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA))
            .isInstanceOf(CuentaNoOperaException.class);
        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA, "123456"))
            .isInstanceOf(CuentaNoOperaException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void verificarConsumeElCodigo() {
        when(retiros.obtener(ana.getId()))
            .thenReturn(Optional.of(hashDe("123456", OperacionSensible.RETIRO, REFERENCIA)));
        when(retiros.consumir(ana.getId())).thenReturn(true);

        servicio.verificar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA, "123456");

        verify(retiros).consumir(ana.getId());
    }

    @Test
    void unCodigoQueOtraVerificacionYaUsoNoSirve() {
        when(retiros.obtener(ana.getId()))
            .thenReturn(Optional.of(hashDe("123456", OperacionSensible.RETIRO, REFERENCIA)));
        when(retiros.consumir(ana.getId())).thenReturn(false);

        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA, "123456"))
            .isInstanceOf(CodigoMfaVencidoException.class);
    }

    @Test
    void sinCodigoVigenteResponde401Vencido() {
        when(depositos.obtener(ana.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA, "123456"))
            .isInstanceOf(CodigoMfaVencidoException.class);
    }

    @Test
    void otroMontoUOtraOperacionCuentanComoCodigoIncorrecto() {
        when(retiros.obtener(ana.getId()))
            .thenReturn(Optional.of(hashDe("123456", OperacionSensible.RETIRO, REFERENCIA)));
        when(retiros.registrarIntentoFallido(ana.getId())).thenReturn(1L);
        when(depositos.obtener(ana.getId()))
            .thenReturn(Optional.of(hashDe("123456", OperacionSensible.RETIRO, REFERENCIA)));
        when(depositos.registrarIntentoFallido(ana.getId())).thenReturn(2L);

        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.RETIRO, "USD:999.00", "123456"))
            .isInstanceOfSatisfying(CodigoMfaInvalidoException.class,
                e -> assertThat(e.getIntentosRestantes()).isEqualTo(4));
        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA, "123456"))
            .isInstanceOfSatisfying(CodigoMfaInvalidoException.class,
                e -> assertThat(e.getIntentosRestantes()).isEqualTo(3));
        verify(retiros, never()).consumir(ana.getId());
    }

    @Test
    void alAgotarLosIntentosElCodigoSeInvalida() {
        when(retiros.obtener(ana.getId()))
            .thenReturn(Optional.of(hashDe("123456", OperacionSensible.RETIRO, REFERENCIA)));
        when(retiros.registrarIntentoFallido(ana.getId())).thenReturn(5L);

        assertThatThrownBy(() -> servicio.verificar(ana.getId(), OperacionSensible.RETIRO, REFERENCIA, "000000"))
            .isInstanceOf(IntentosMfaAgotadosException.class);
        verify(retiros).eliminar(ana.getId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void elConstructorDeSpringUsaLasLlavesDeCadaOperacionEnDb05() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valores = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valores);
        OtpOperacionServicio conRedis = new OtpOperacionServicio(usuarios, codigos, redis, envio, limites,
            Fixtures.propiedades("pimienta"), Fixtures.propiedadesRegistro());

        assertThatThrownBy(() -> conRedis.verificar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA, "123456"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        verify(valores).get("otp:deposito:" + ana.getId());
    }

    @Test
    void unUsuarioSinMfaNoRecibeCodigoYSuOperacionPasaSinMirarlo() {
        ana.eximirMfa(true, Fixtures.AHORA);

        DesafioMfa desafio = servicio.solicitar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA);
        servicio.verificar(ana.getId(), OperacionSensible.DEPOSITO, REFERENCIA, "000000");

        assertThat(desafio.canal()).isEqualTo(OtpOperacionServicio.CANAL_EXENTO);
        verifyNoInteractions(envio, depositos, limites);
    }
}
