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
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.LimitesAcceso;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class ContrasenaServicioTest {

    private UsuarioRepositorio usuarios;
    private BCryptPasswordEncoder codificador;
    private CodigosMfa codigos;
    private AlmacenMfa almacen;
    private EnvioMfa envio;
    private SesionServicio sesiones;
    private LimitesAcceso limites;
    private ContrasenaServicio servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        codificador = new BCryptPasswordEncoder(4);
        codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        almacen = mock(AlmacenMfa.class);
        envio = mock(EnvioMfa.class);
        sesiones = mock(SesionServicio.class);
        limites = mock(LimitesAcceso.class);
        servicio = new ContrasenaServicio(usuarios, codificador, codigos, almacen, envio, sesiones, limites,
            Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC), Fixtures.propiedades("pimienta", "correo"),
            Fixtures.propiedadesRegistro());
        ana = Fixtures.usuario(codificador.encode("Actual12345"));
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(ana));
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
    }

    @Test
    void solicitarEnviaUnCodigoAlCorreoYGuardaSoloSuHash() {
        AtomicReference<String> enviado = new AtomicReference<>();
        doAnswer(i -> {
            enviado.set(i.getArgument(1));
            return null;
        }).when(envio).enviarCodigo(eq("ana@ejemplo.com"), anyString());
        when(almacen.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(1L);

        servicio.solicitar("ANA@ejemplo.com");

        verify(limites).esperarEntreEnvios("recuperacion", LimitesAcceso.huellaCorreo("ana@ejemplo.com"));
        verify(almacen).guardar(ana.getId(), codigos.hash(ana.getId(), enviado.get()), Duration.ofMinutes(5));
    }

    @Test
    void solicitarParaUnCorreoInexistenteOPendienteNoEnvia() {
        servicio.solicitar("nadie@ejemplo.com");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(Fixtures.usuarioPendiente("h")));
        servicio.solicitar("ana@ejemplo.com");

        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void solicitarRespetaElLimiteDeLaVentanaYBorraElCodigoSiMs08Falla() {
        when(almacen.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(6L);
        assertThatThrownBy(() -> servicio.solicitar("ana@ejemplo.com")).isInstanceOf(EnviosAgotadosException.class);

        when(almacen.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(1L);
        doThrow(new EnvioMfaException("caído", null)).when(envio).enviarCodigo(anyString(), anyString());
        assertThatThrownBy(() -> servicio.solicitar("ana@ejemplo.com")).isInstanceOf(EnvioMfaException.class);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void restablecerCambiaLaContrasenaCierraSesionesYDesbloquea() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "123456")));

        servicio.restablecer("ana@ejemplo.com", "123456", "Nueva12345abc");

        assertThat(codificador.matches("Nueva12345abc", ana.getHashContrasena())).isTrue();
        verify(almacen).eliminar(ana.getId());
        verify(sesiones).revocarTodas(ana);
        verify(limites).desbloquear("ana@ejemplo.com");
    }

    @Test
    void restablecerConCodigoIncorrectoInformaLosIntentosYAlAgotarlosLoInvalida() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "123456")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(1L, 5L);

        assertThatThrownBy(() -> servicio.restablecer("ana@ejemplo.com", "000000", "Nueva12345abc"))
            .isInstanceOfSatisfying(CodigoMfaInvalidoException.class,
                e -> assertThat(e.getIntentosRestantes()).isEqualTo(4));
        assertThatThrownBy(() -> servicio.restablecer("ana@ejemplo.com", "000000", "Nueva12345abc"))
            .isInstanceOf(IntentosMfaAgotadosException.class);
        verify(almacen).eliminar(ana.getId());
        verify(sesiones, never()).revocarTodas(any());
    }

    @Test
    void restablecerSinCodigoOConCuentaInactivaEsVencido() {
        assertThatThrownBy(() -> servicio.restablecer("ana@ejemplo.com", "123456", "Nueva12345abc"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        ana.cambiarEstado(EstadoUsuario.INACTIVO, Fixtures.AHORA);
        assertThatThrownBy(() -> servicio.restablecer("ana@ejemplo.com", "123456", "Nueva12345abc"))
            .isInstanceOf(CodigoMfaVencidoException.class);
    }

    @Test
    void cambiarExigeLaContrasenaActualYUnaDistinta() {
        assertThatThrownBy(() -> servicio.cambiar(ana.getId(), "Otra12345", "Nueva12345abc"))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("contrasenaActual"));
        assertThatThrownBy(() -> servicio.cambiar(ana.getId(), "Actual12345", "Actual12345"))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("contrasenaNueva"));

        servicio.cambiar(ana.getId(), "Actual12345", "Nueva12345abc");

        assertThat(codificador.matches("Nueva12345abc", ana.getHashContrasena())).isTrue();
        verify(sesiones).revocarTodas(ana);
    }
}
