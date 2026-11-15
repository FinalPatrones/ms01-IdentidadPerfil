package co.edu.udistrital.accionesud.identidad.avatar;

/** Blobs de los avatares en db21 (contenedor {@code avatares}). */
public interface AlmacenAvatares {

    /** Falso si no hay credenciales: no se intenta subir nada. */
    boolean disponible();

    /** Sube un blob nuevo; si ya existe no lo pisa (son inmutables) y se da por subido. */
    void subir(String nombre, byte[] contenido, String tipoContenido);

    byte[] leer(String nombre);

    /** Borra el blob; si ya no existía no es error. */
    void borrar(String nombre);
}
