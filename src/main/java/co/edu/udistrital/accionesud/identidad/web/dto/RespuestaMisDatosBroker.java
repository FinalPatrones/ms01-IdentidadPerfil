package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.servicio.CorreccionDatosBrokerServicio.VistaDatosBroker;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta de {@code GET/PUT /usuarios/me/datos-broker}: los datos que se enviaron a Alpaca
 * (documento enmascarado), el estado de la cuenta, el rechazo si lo hubo y si se pueden corregir.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RespuestaMisDatosBroker(
        String nombre, String apellido, Identificacion identificacion, DatosBroker.Direccion direccion,
        String cuentaBrokerEstado, RespuestaUsuario.RechazoCuenta rechazo, boolean corregible) {

    public static RespuestaMisDatosBroker de(VistaDatosBroker vista) {
        Perfil perfil = vista.perfil();
        DatosBroker.Identificacion id = vista.identificacion();
        RespuestaUsuario.RechazoCuenta rechazo = Perfil.RECHAZADA.equals(perfil.getCuentaBrokerEstado())
            ? new RespuestaUsuario.RechazoCuenta(perfil.getCuentaBrokerMotivo(),
                List.copyOf(perfil.getCuentaBrokerCampos()), perfil.isCuentaBrokerInterno())
            : null;
        return new RespuestaMisDatosBroker(
            vista.usuario().getNombre(), vista.usuario().getApellido(),
            new Identificacion(id.tipoDocumento().name(), id.numeroDocumento(), id.fechaNacimiento(),
                id.paisCiudadania(), id.paisNacimiento(), id.paisResidenciaFiscal()),
            vista.datos().direccion(), perfil.getCuentaBrokerEstado(), rechazo, perfil.puedeCorregirDatosBroker());
    }

    @Override
    public String toString() {
        return "RespuestaMisDatosBroker[***]";
    }

    /** {@code numeroDocumento} enmascarado: solo los 3 últimos dígitos. */
    public record Identificacion(
            String tipoDocumento, String numeroDocumento, LocalDate fechaNacimiento, String paisCiudadania,
            String paisNacimiento, String paisResidenciaFiscal) {

        @Override
        public String toString() {
            return "Identificacion[tipoDocumento=" + tipoDocumento + "]";
        }
    }
}
