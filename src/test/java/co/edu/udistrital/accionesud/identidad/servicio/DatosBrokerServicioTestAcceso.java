package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;

/** Expone {@link DatosBrokerServicioTest#datosDe} a las pruebas de otros paquetes. */
public final class DatosBrokerServicioTestAcceso {

    private DatosBrokerServicioTestAcceso() {
    }

    public static DatosBroker datos(Usuario usuario) {
        return DatosBrokerServicioTest.datosDe(usuario);
    }
}
