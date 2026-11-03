package co.edu.udistrital.accionesud.identidad.eventos;

import java.util.Set;

/**
 * Vhost de cada evento que publica ms01 (contratos de eventos §2): E01
 * {@code UsuarioRegistrado} y E03 {@code UsuarioEstadoCambiado} van a {@code /critico}
 * (el Shovel los copia a {@code /soporte}); E02 {@code PreferenciasActualizadas}
 * va directo a {@code /soporte} porque no lo necesita nadie del dominio crítico.
 */
public final class CanalesEventos {

    private static final Set<String> DE_SOPORTE = Set.of("PreferenciasActualizadas");

    private CanalesEventos() {
    }

    public static boolean vaASoporte(String tipoEvento) {
        return DE_SOPORTE.contains(tipoEvento);
    }
}
