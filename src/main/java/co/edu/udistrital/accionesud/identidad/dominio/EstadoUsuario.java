package co.edu.udistrital.accionesud.identidad.dominio;

/** Estados del usuario; coinciden con la tabla {@code estado_usuario}. */
public enum EstadoUsuario {
    /** Registrado; falta validar el código enviado al correo o al teléfono (HU-06 CA2). */
    PENDIENTE_VERIFICACION,
    ACTIVO,
    OPERACIONES_RESTRINGIDAS
}
