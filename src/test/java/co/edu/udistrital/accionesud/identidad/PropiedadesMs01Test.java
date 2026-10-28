package co.edu.udistrital.accionesud.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class PropiedadesMs01Test {

    private static PropiedadesMs01.Mfa mfa(String canal) {
        return new PropiedadesMs01.Mfa(Duration.ofMinutes(5), 5, "", canal);
    }

    @Test
    void elCanalPorDefectoEsCorreo() {
        assertThat(mfa(null).canal()).isEqualTo("correo");
        assertThat(mfa(" ").canal()).isEqualTo("correo");
        assertThat(mfa(null).porCorreo()).isTrue();
    }

    @Test
    void soloElCorreoVaALaDireccionDelUsuario() {
        assertThat(mfa("sms").porCorreo()).isFalse();
        assertThat(mfa("whatsapp").porCorreo()).isFalse();
        assertThat(mfa(" Correo ").porCorreo()).isTrue();
    }

    @Test
    void normalizaElCanal() {
        assertThat(mfa(" WhatsApp ").canal()).isEqualTo("whatsapp");
    }

    @Test
    void rechazaUnCanalDesconocido() {
        assertThatThrownBy(() -> mfa("paloma")).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("MS01_MFA_CANAL");
    }
}
