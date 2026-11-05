package co.edu.udistrital.accionesud.identidad.web.validacion;

/** Expresiones y mensajes de validación compartidos por los DTO. */
public final class Reglas {

    public static final String TELEFONO = "^\\+[1-9]\\d{7,14}$";
    public static final String MENSAJE_TELEFONO = "debe estar en formato E.164 (+573001234567)";
    public static final String CONTRASENA = "^(?=.*[A-Za-z])(?=.*\\d).+$";
    public static final String MENSAJE_CONTRASENA = "debe combinar letras y números";
    public static final String MENSAJE_LARGO_CONTRASENA = "debe tener entre 10 y 72 caracteres";
    public static final int CONTRASENA_MINIMO = 10;
    public static final int CONTRASENA_MAXIMO = 72;
    public static final String CODIGO = "^\\d{6}$";
    public static final String MENSAJE_CODIGO = "debe tener 6 dígitos";
    /** Referencia del código de operación (ms06: {@code USD:150.00}). */
    public static final String REFERENCIA_OTP = "^[A-Za-z0-9:._-]{1,100}$";
    public static final String MENSAJE_REFERENCIA_OTP = "1 a 100 letras, números o : . _ -";
    public static final String MERCADO = "^[A-Z][A-Z0-9]{1,9}$";
    public static final String SECTOR = "^[A-Z][A-Z0-9_]{1,29}$";
    public static final String NIVELES = "PRINCIPIANTE|INTERMEDIO|AVANZADO";

    private Reglas() {
    }
}
