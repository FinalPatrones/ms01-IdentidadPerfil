package co.edu.udistrital.accionesud.identidad.mfa;

/** El código no coincide; quedan intentos (401). */
public class CodigoMfaInvalidoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int intentosRestantes;

    public CodigoMfaInvalidoException(int intentosRestantes) {
        super("Código incorrecto");
        this.intentosRestantes = intentosRestantes;
    }

    public int getIntentosRestantes() {
        return intentosRestantes;
    }
}
