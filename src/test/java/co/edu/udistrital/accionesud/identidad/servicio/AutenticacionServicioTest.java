package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens.TokenAcceso;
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
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio.SesionEmitida;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AutenticacionServicioTest {

    private UsuarioRepositorio usuarios;
    private CodigosMfa codigos;
    private AlmacenMfa almacen;
    private EnvioMfa envio;
    private SesionServicio sesiones;
    private LimitesAcceso limites;
    private AutenticacionServicio servicio;
    private Usuario ana;

    @BeforeEach
    @SuppressWarnings("deprecation")
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        PasswordEncoder codificador = NoOpPasswordEncoder.getInstance();
        codigos = new CodigosMfa(Fixtures.propiedades("pimienta"));
        almacen = mock(AlmacenMfa.class);
        envio = mock(EnvioMfa.class);
        sesiones = mock(SesionServicio.class);
        limites = mock(LimitesAcceso.class);
        servicio = new AutenticacionServicio(
            usuarios, codificador, codigos, almacen, envio, sesiones, limites, Fixtures.propiedades(),
            Fixtures.propiedadesRegistro());
        ana = Fixtures.usuario("Secreta123");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(ana));
    }

    @Test
    void loginCorrectoGuardaElHashYEnviaElMismoCodigo() {
        AtomicReference<String> codigoEnviado = new AtomicReference<>();
        org.mockito.Mockito.doAnswer(i -> {
            codigoEnviado.set(i.getArgument(1));
            return null;
        }).when(envio).enviarCodigo(eq(Fixtures.TELEFONO), anyString());

        DesafioMfa desafio = servicio.iniciarSesion(" ANA@ejemplo.com", "Secreta123", Fixtures.IP).desafio();

        assertThat(desafio).isEqualTo(new DesafioMfa("sms", "+57******4567", 300));
        String hashEsperado = codigos.hash(ana.getId(), codigoEnviado.get());
        verify(almacen).guardar(ana.getId(), hashEsperado, Duration.ofMinutes(5));
    }

    @Test
    @SuppressWarnings("deprecation")
    void elDesafioInformaElCanalConfigurado() {
        AutenticacionServicio porWhatsapp = new AutenticacionServicio(
            usuarios, NoOpPasswordEncoder.getInstance(), codigos, almacen, envio, sesiones, limites,
            Fixtures.propiedades("pimienta", "whatsapp"), Fixtures.propiedadesRegistro());

        assertThat(porWhatsapp.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP).desafio().canal())
            .isEqualTo("whatsapp");
    }

    @Test
    @SuppressWarnings("deprecation")
    void porCorreoEnviaElCodigoALaDireccionDelUsuario() {
        AutenticacionServicio porCorreo = new AutenticacionServicio(
            usuarios, NoOpPasswordEncoder.getInstance(), codigos, almacen, envio, sesiones, limites,
            Fixtures.propiedades("pimienta", "correo"), Fixtures.propiedadesRegistro());

        DesafioMfa desafio = porCorreo.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP).desafio();

        assertThat(desafio).isEqualTo(new DesafioMfa("correo", "an***@ejemplo.com", 300));
        verify(envio).enviarCodigo(eq("ana@ejemplo.com"), anyString());
    }

    @Test
    void contrasenaIncorrectaNoEnviaCodigo() {
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Otra12345", Fixtures.IP))
            .isInstanceOf(CredencialesInvalidasException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
        verify(almacen, never()).guardar(any(), anyString(), any());
    }

    @Test
    void correoInexistenteDaElMismoErrorQueContrasenaIncorrecta() {
        PasswordEncoder espia = mock(PasswordEncoder.class);
        when(espia.encode(anyString())).thenReturn("relleno");
        AutenticacionServicio conEspia = new AutenticacionServicio(
            usuarios, espia, codigos, almacen, envio, sesiones, limites, Fixtures.propiedades(),
            Fixtures.propiedadesRegistro());

        assertThatThrownBy(() -> conEspia.iniciarSesion("nadie@ejemplo.com", "Secreta123", Fixtures.IP))
            .isInstanceOf(CredencialesInvalidasException.class)
            .hasMessage("Correo o contraseña incorrectos");
        // Compara contra el hash de relleno para gastar el mismo tiempo.
        verify(espia).matches("Secreta123", "relleno");
    }

    @Test
    void siMs08FallaSeBorraElCodigoYSePropagaElError() {
        doThrow(new EnvioMfaException("caído", null)).when(envio).enviarCodigo(anyString(), anyString());

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP))
            .isInstanceOf(EnvioMfaException.class);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void codigoCorrectoAbreLaSesionYLoConsume() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        SesionEmitida sesion = new SesionEmitida(new TokenAcceso("jwt", "Bearer", 900), "refresh", Duration.ofDays(7));
        when(sesiones.iniciar(ana)).thenReturn(sesion);

        assertThat(servicio.verificarMfa("ana@ejemplo.com", "654321")).isEqualTo(sesion);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void sinCodigoVigenteEsVencido() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
    }

    @Test
    void usuarioInexistenteEnVerificacionEsVencido() {
        assertThatThrownBy(() -> servicio.verificarMfa("nadie@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
    }

    @Test
    void codigoIncorrectoInformaLosIntentosRestantes() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(2L);

        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "000000"))
            .isInstanceOfSatisfying(CodigoMfaInvalidoException.class,
                e -> assertThat(e.getIntentosRestantes()).isEqualTo(3));
        verify(almacen, never()).eliminar(ana.getId());
        verify(sesiones, never()).iniciar(any());
    }

    @Test
    void alAgotarLosIntentosSeInvalidaElCodigoYSeBloqueaElLogin() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(5L);

        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "000000"))
            .isInstanceOf(IntentosMfaAgotadosException.class);
        verify(almacen).eliminar(ana.getId());
        verify(limites).bloquear("ana@ejemplo.com");
    }

    @Test
    void contrasenaIncorrectaSumaUnFalloYLaCorrectaLosLimpia() {
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Otra12345", Fixtures.IP))
            .isInstanceOf(CredencialesInvalidasException.class);
        verify(limites).registrarFalloLogin("ana@ejemplo.com", Fixtures.IP);

        servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP).desafio();
        verify(limites).loginCorrecto("ana@ejemplo.com");
    }

    @Test
    void unLoginBloqueadoNoMiraLaContrasena() {
        doThrow(new DemasiadosIntentosException("bloqueado", Duration.ofMinutes(10)))
            .when(limites).comprobarLogin("ana@ejemplo.com", Fixtures.IP);

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP))
            .isInstanceOf(DemasiadosIntentosException.class);
        verify(usuarios, never()).findByCorreo(anyString());
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void unaCuentaInactivaNoRecibeCodigoNiToken() {
        ana.cambiarEstado(EstadoUsuario.INACTIVO, Fixtures.AHORA);

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP))
            .isInstanceOf(CuentaInactivaException.class);
        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void unaCuentaRestringidaSiEntra() {
        ana.cambiarEstado(EstadoUsuario.OPERACIONES_RESTRINGIDAS, Fixtures.AHORA);

        assertThat(servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP).desafio().canal())
            .isEqualTo("sms");
    }

    @Test
    void reenviarSinLoginEnCursoNoHaceNada() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.empty());

        assertThat(servicio.reenviarCodigo("ana@ejemplo.com")).isEmpty();
        assertThat(servicio.reenviarCodigo("nadie@ejemplo.com")).isEmpty();
        verify(envio, never()).enviarCodigo(anyString(), anyString());
        verify(limites, never()).esperarEntreEnvios(anyString(), anyString());
    }

    @Test
    void reenviarConLoginEnCursoRespetaLaEsperaYEnviaOtroCodigo() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of("hash"));
        when(almacen.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(1L);

        assertThat(servicio.reenviarCodigo("ana@ejemplo.com")).contains(new DesafioMfa("sms", "+57******4567", 300));
        verify(limites).esperarEntreEnvios("mfa", ana.getId().toString());
        verify(envio).enviarCodigo(eq(Fixtures.TELEFONO), anyString());
    }

    @Test
    void reenviarMasDeLaCuentaDeLaVentanaDa429() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of("hash"));
        when(almacen.registrarEnvio(ana.getId(), Duration.ofMinutes(15))).thenReturn(6L);

        assertThatThrownBy(() -> servicio.reenviarCodigo("ana@ejemplo.com"))
            .isInstanceOf(EnviosAgotadosException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void unaCuentaSinVerificarNoPuedeIniciarSesion() {
        Usuario pendiente = Fixtures.usuarioPendiente("Secreta123");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(pendiente));

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP))
            .isInstanceOf(CuentaSinVerificarException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
    }

    @Test
    void elCodigoDeVerificacionNoSirveParaObtenerToken() {
        Usuario pendiente = Fixtures.usuarioPendiente("Secreta123");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(pendiente));
        when(almacen.obtener(pendiente.getId())).thenReturn(Optional.of(codigos.hash(pendiente.getId(), "654321")));

        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "654321"))
            .isInstanceOf(CodigoMfaVencidoException.class);
        verify(sesiones, never()).iniciar(any());
    }

    @Test
    void enmascaraElTelefono() {
        assertThat(AutenticacionServicio.enmascararTelefono("+573001234567")).isEqualTo("+57******4567");
        assertThat(AutenticacionServicio.enmascararTelefono("+1234")).isEqualTo("***");
    }

    @Test
    void enmascaraElCorreo() {
        assertThat(AutenticacionServicio.enmascararCorreo("ana.perez@ejemplo.com")).isEqualTo("an***@ejemplo.com");
        assertThat(AutenticacionServicio.enmascararCorreo("a@ejemplo.com")).isEqualTo("a***@ejemplo.com");
        assertThat(AutenticacionServicio.enmascararCorreo("sin-arroba")).isEqualTo("***");
    }

    @Test
    void unUsuarioSinMfaRecibeLaSesionSinCodigo() {
        ana.eximirMfa(true, Fixtures.AHORA);
        SesionEmitida sesion = new SesionEmitida(new TokenAcceso("jwt", "Bearer", 900), "r", Duration.ofDays(7));
        when(sesiones.iniciar(ana)).thenReturn(sesion);

        AutenticacionServicio.InicioSesion inicio =
            servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP);

        assertThat(inicio.sesionAbierta()).isTrue();
        assertThat(inicio.sesion()).isSameAs(sesion);
        assertThat(inicio.desafio()).isNull();
        verifyNoInteractions(envio, almacen);
    }

    @Test
    void alVolverAExigirElMfaElLoginPideCodigoOtraVez() {
        ana.eximirMfa(true, Fixtures.AHORA);
        ana.eximirMfa(false, Fixtures.AHORA);

        AutenticacionServicio.InicioSesion inicio =
            servicio.iniciarSesion("ana@ejemplo.com", "Secreta123", Fixtures.IP);

        assertThat(inicio.sesionAbierta()).isFalse();
        assertThat(inicio.desafio().canal()).isEqualTo("sms");
        verify(envio).enviarCodigo(eq(Fixtures.TELEFONO), anyString());
        verify(sesiones, never()).iniciar(any());
    }
}
