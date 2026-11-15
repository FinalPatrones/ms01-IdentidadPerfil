package co.edu.udistrital.accionesud.identidad.avatar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaletaAvatarTest {

    @Test
    void elColorCoincideConElBackfillSqlYConElFrontend() {
        // Valores calculados con hashlib (mismo algoritmo que V10 y core/avatar.ts).
        assertThat(PaletaAvatar.color(UUID.fromString("6f1c2b7e-0d4a-4c1e-9a3b-2f5e8d7c6b5a"))).isEqualTo("#6E6E00");
        assertThat(PaletaAvatar.color(UUID.fromString("00000000-0000-4000-8000-000000000000"))).isEqualTo("#4A64AE");
        assertThat(PaletaAvatar.color(UUID.fromString("11111111-2222-4333-8444-555555555555"))).isEqualTo("#9E4869");
    }

    @Test
    void siempreDevuelveUnColorDeLaPaleta() {
        for (int i = 0; i < 500; i++) {
            assertThat(PaletaAvatar.PALETA_V1).contains(PaletaAvatar.color(UUID.randomUUID()));
        }
    }

    @Test
    void elSvgEsCircularYSoloLlevaElColorDeLaPaleta() {
        String svg = PaletaAvatar.svg("#196EA9");
        assertThat(svg).startsWith("<svg").endsWith("</svg>").contains("fill=\"#196EA9\"")
            .contains("<clipPath id=\"c\"><circle cx=\"128\" cy=\"128\" r=\"128\"/>");
        assertThatThrownBy(() -> PaletaAvatar.svg("red\"/><script>"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void hexEsElSha256EnMinusculas() {
        assertThat(PaletaAvatar.hex("abc".getBytes(StandardCharsets.UTF_8)))
            .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
