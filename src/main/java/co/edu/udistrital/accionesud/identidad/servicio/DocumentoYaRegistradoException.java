package co.edu.udistrital.accionesud.identidad.servicio;

/** Ya existe una cuenta con ese documento de identidad (409). */
public class DocumentoYaRegistradoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DocumentoYaRegistradoException() {
        super("Ya existe una cuenta con ese documento de identidad");
    }

    public DocumentoYaRegistradoException(Throwable causa) {
        super("Ya existe una cuenta con ese documento de identidad", causa);
    }
}
