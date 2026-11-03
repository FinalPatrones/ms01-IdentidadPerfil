package co.edu.udistrital.accionesud.identidad.sesion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LimitesAccesoTest {

    private static final String CORREO = "Ana@Ejemplo.com ";
    private ContadoresRedis contadores;
    private LimitesAcceso limites;
    private String bloqueo;
    private String fallos;
    private String fallosIp;

    @BeforeEach
    void preparar() {
        contadores = mock(ContadoresRedis.class);
        when(contadores.restante(anyString())).thenReturn(Duration.ZERO);
        limites = new LimitesAcceso(contadores, Fixtures.propiedadesSesion());
        bloqueo = LimitesAcceso.llaveBloqueo(CORREO);
        fallos = LimitesAcceso.llaveFallos(CORREO);
        fallosIp = LimitesAcceso.llaveFallosIp(Fixtures.IP);
    }

    @Test
    void lasLlavesNoLlevanElCorreoEnClaroYNoDistinguenMayusculas() {
        assertThat(bloqueo).startsWith("login:bloqueo:").doesNotContain("ejemplo");
        assertThat(LimitesAcceso.huellaCorreo("ana@ejemplo.com")).isEqualTo(LimitesAcceso.huellaCorreo(CORREO))
            .hasSize(32);
    }

    @Test
    void sinBloqueoNiFallosPasa() {
        limites.comprobarLogin(CORREO, Fixtures.IP);
        limites.comprobarLogin(CORREO, null);
    }

    @Test
    void unCorreoBloqueadoDa429ConLoQueFalta() {
        when(contadores.restante(bloqueo)).thenReturn(Duration.ofMinutes(7));

        assertThatThrownBy(() -> limites.comprobarLogin(CORREO, Fixtures.IP))
            .isInstanceOfSatisfying(DemasiadosIntentosException.class,
                e -> assertThat(e.getEspera()).isEqualTo(Duration.ofMinutes(7)));
    }

    @Test
    void unaIpConDemasiadosFallosDa429() {
        when(contadores.valor(fallosIp)).thenReturn(20L);
        when(contadores.restante(fallosIp)).thenReturn(Duration.ofMinutes(3));

        assertThatThrownBy(() -> limites.comprobarLogin(CORREO, Fixtures.IP))
            .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void alQuintoFalloSeBloqueaElCorreo() {
        when(contadores.incrementar(fallos, Duration.ofMinutes(15))).thenReturn(4L, 5L);

        limites.registrarFalloLogin(CORREO, Fixtures.IP);
        verify(contadores, never()).marcar(bloqueo, Duration.ofMinutes(15));

        limites.registrarFalloLogin(CORREO, null);
        verify(contadores).marcar(bloqueo, Duration.ofMinutes(15));
        verify(contadores).incrementar(fallosIp, Duration.ofMinutes(15));
    }

    @Test
    void loginCorrectoYDesbloquearLimpianLosContadores() {
        limites.loginCorrecto(CORREO);
        verify(contadores).borrar(fallos);

        limites.desbloquear(CORREO);
        verify(contadores).borrar(fallos, bloqueo);
    }

    @Test
    void laEsperaEntreEnviosDa429SiLaMarcaExiste() {
        when(contadores.reservar("mfa:espera:u1", Duration.ofSeconds(60))).thenReturn(true, false);
        when(contadores.restante("mfa:espera:u1")).thenReturn(Duration.ofSeconds(42));

        limites.esperarEntreEnvios("mfa", "u1");
        assertThatThrownBy(() -> limites.esperarEntreEnvios("mfa", "u1"))
            .isInstanceOfSatisfying(DemasiadosIntentosException.class,
                e -> assertThat(e.getEspera()).isEqualTo(Duration.ofSeconds(42)));

        limites.marcarEnvio("mfa", "u2");
        verify(contadores).marcar("mfa:espera:u2", Duration.ofSeconds(60));
    }
}
