package co.edu.udistrital.accionesud.identidad.servicio;

/** La contraseña es correcta pero el teléfono aún no se verificó (403). */
public class CuentaSinVerificarException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CuentaSinVerificarException() {
        super("Verifique su teléfono con el código que le enviamos antes de iniciar sesión");
    }
}
