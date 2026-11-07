# 2026-11-06 · ms01 caído: dos migraciones V6

**Síntoma (CD de PR #5):** `FlywayException: Found more than one migration with version 6`
(`V6__telegram.sql` y `V6__habeas_datos.sql`). El healthcheck en `127.0.0.1:8101` nunca respondió.

**Causa:** las ramas de Telegram (#5) y Habeas Data (#6) crearon cada una su V6. Cada PR por
separado pasaba la calidad; unidas en `main` chocan.

**Cuál se renumeró:** el despliegue de #7 (00:52 UTC) arrancó bien con `V6__habeas_datos`, así que
esa ya está aplicada en `flyway_schema_history` de producción y no se toca (cambiarla rompería el
checksum). Telegram nunca llegó a aplicarse → pasa a `V7__telegram.sql`.

**Prevención:** `MigracionesTest` falla si dos archivos de `db/migration` comparten versión.
Si se trabaja en dos ramas a la vez, renumerar al hacer merge de `main` en la rama.

Ojo en local: `target/classes` conserva el archivo con el nombre viejo; usar `./mvnw clean verify`.
