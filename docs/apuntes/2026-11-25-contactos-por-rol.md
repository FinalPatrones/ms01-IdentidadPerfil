# 2026-11-25 · Contactos del personal interno por rol (S7-08, AUD-312)

## Qué se hizo

- `GET /interno/usuarios/contactos?rol=ADMINISTRADOR&rol=OFICIAL_CUMPLIMIENTO` (red backend, sin JWT, grupo "Interno" de OpenAPI): lista `{ usuarioId, nombre, correo, telefono }` de quienes tienen alguno de los roles y pueden iniciar sesión (`ACTIVO` u `OPERACIONES_RESTRINGIDAS`). Un usuario con dos de los roles aparece una vez.
- `ContactoServicio.conRoles` reutiliza la consulta `UsuarioRepositorio.conRol` (la del catálogo de comisionistas).

## Por qué

ms08 tiene que avisar al oficial de cumplimiento, al administrador y, si se confirma un fraude, a la junta directiva (`AnomaliaDetectada` y `CasoFraudeActualizado` de ms09). Hasta hoy ms08 solo podía pedir el contacto de un usuario por su id; no sabía quién tiene cada rol. Se eligió un endpoint interno síncrono en lugar de replicar roles en ms08 por eventos: el personal interno es poco y cambia poco, y así no se agrega otro evento ni otra réplica.

## Verificación

- `./mvnw -B verify`: compila con `-Xlint:all -Werror`, Checkstyle y PMD sin hallazgos (PMD pidió no instanciar en el ciclo: se usó un stream con `toMap`), pruebas unitarias y de controlador verdes.
