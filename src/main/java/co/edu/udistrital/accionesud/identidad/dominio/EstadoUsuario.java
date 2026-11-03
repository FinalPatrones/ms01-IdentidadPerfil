package co.edu.udistrital.accionesud.identidad.dominio;

/** Estados del usuario; coinciden con la tabla {@code estado_usuario}. */
public enum EstadoUsuario {
    /** Registrado; falta validar el código enviado al correo o al teléfono (HU-06 CA2). */
    PENDIENTE_VERIFICACION,
    ACTIVO,
    /** Bloqueado por cumplimiento (ms09) o por un administrador: consulta, pero no opera. */
    OPERACIONES_RESTRINGIDAS,
    /** Desactivado por un administrador: no inicia sesión ni refresca el token (HU-09 CA1). */
    INACTIVO;

    /** Puede iniciar sesión y recibir tokens (HU-07 CA3: el restringido entra, pero no opera). */
    public boolean permiteSesion() {
        return this == ACTIVO || this == OPERACIONES_RESTRINGIDAS;
    }
}
