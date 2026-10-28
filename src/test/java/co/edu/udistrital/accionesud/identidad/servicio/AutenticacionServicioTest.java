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
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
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
    private EmisorTokens emisor;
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
        emisor = mock(EmisorTokens.class);
        servicio = new AutenticacionServicio(
            usuarios, codificador, codigos, almacen, envio, emisor, Fixtures.propiedades());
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

        DesafioMfa desafio = servicio.iniciarSesion(" ANA@ejemplo.com", "Secreta123");

        assertThat(desafio).isEqualTo(new DesafioMfa("sms", "+57******4567", 300));
        String hashEsperado = codigos.hash(ana.getId(), codigoEnviado.get());
        verify(almacen).guardar(ana.getId(), hashEsperado, Duration.ofMinutes(5));
    }

    @Test
    @SuppressWarnings("deprecation")
    void elDesafioInformaElCanalConfigurado() {
        AutenticacionServicio porWhatsapp = new AutenticacionServicio(
            usuarios, NoOpPasswordEncoder.getInstance(), codigos, almacen, envio, emisor,
            Fixtures.propiedades("pimienta", "whatsapp"));

        assertThat(porWhatsapp.iniciarSesion("ana@ejemplo.com", "Secreta123").canal()).isEqualTo("whatsapp");
    }

    @Test
    @SuppressWarnings("deprecation")
    void porCorreoEnviaElCodigoALaDireccionDelUsuario() {
        AutenticacionServicio porCorreo = new AutenticacionServicio(
            usuarios, NoOpPasswordEncoder.getInstance(), codigos, almacen, envio, emisor,
            Fixtures.propiedades("pimienta", "correo"));

        DesafioMfa desafio = porCorreo.iniciarSesion("ana@ejemplo.com", "Secreta123");

        assertThat(desafio).isEqualTo(new DesafioMfa("correo", "an***@ejemplo.com", 300));
        verify(envio).enviarCodigo(eq("ana@ejemplo.com"), anyString());
    }

    @Test
    void contrasenaIncorrectaNoEnviaCodigo() {
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Otra12345"))
            .isInstanceOf(CredencialesInvalidasException.class);
        verify(envio, never()).enviarCodigo(anyString(), anyString());
        verify(almacen, never()).guardar(any(), anyString(), any());
    }

    @Test
    void correoInexistenteDaElMismoErrorQueContrasenaIncorrecta() {
        PasswordEncoder espia = mock(PasswordEncoder.class);
        when(espia.encode(anyString())).thenReturn("relleno");
        AutenticacionServicio conEspia = new AutenticacionServicio(
            usuarios, espia, codigos, almacen, envio, emisor, Fixtures.propiedades());

        assertThatThrownBy(() -> conEspia.iniciarSesion("nadie@ejemplo.com", "Secreta123"))
            .isInstanceOf(CredencialesInvalidasException.class)
            .hasMessage("Correo o contraseña incorrectos");
        // Compara contra el hash de relleno para gastar el mismo tiempo.
        verify(espia).matches("Secreta123", "relleno");
    }

    @Test
    void siMs08FallaSeBorraElCodigoYSePropagaElError() {
        doThrow(new EnvioMfaException("caído", null)).when(envio).enviarCodigo(anyString(), anyString());

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123"))
            .isInstanceOf(EnvioMfaException.class);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void codigoCorrectoEmiteElTokenYLoConsume() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        TokenAcceso token = new TokenAcceso("jwt", "Bearer", 900);
        when(emisor.emitir(ana)).thenReturn(token);

        assertThat(servicio.verificarMfa("ana@ejemplo.com", "654321")).isEqualTo(token);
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
        verify(emisor, never()).emitir(any());
    }

    @Test
    void alAgotarLosIntentosSeInvalidaElCodigo() {
        when(almacen.obtener(ana.getId())).thenReturn(Optional.of(codigos.hash(ana.getId(), "654321")));
        when(almacen.registrarIntentoFallido(ana.getId())).thenReturn(5L);

        assertThatThrownBy(() -> servicio.verificarMfa("ana@ejemplo.com", "000000"))
            .isInstanceOf(IntentosMfaAgotadosException.class);
        verify(almacen).eliminar(ana.getId());
    }

    @Test
    void unaCuentaSinVerificarNoPuedeIniciarSesion() {
        Usuario pendiente = Fixtures.usuarioPendiente("Secreta123");
        when(usuarios.findByCorreo("ana@ejemplo.com")).thenReturn(Optional.of(pendiente));

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@ejemplo.com", "Secreta123"))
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
        verify(emisor, never()).emitir(any());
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
}
