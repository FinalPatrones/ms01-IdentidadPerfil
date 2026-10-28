package co.edu.udistrital.accionesud.identidad.mfa;

/** Se agotaron los intentos del código; se invalidó y hay que iniciar sesión otra vez (429). */
public class IntentosMfaAgotadosException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public IntentosMfaAgotadosException() {
        super("Se agotaron los intentos; inicie sesión de nuevo");
    }

    public IntentosMfaAgotadosException(String mensaje) {
        super(mensaje);
    }
}
