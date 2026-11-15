# Foto de perfil y avatar de color (15-nov-2026)

**Tarea:** AUD-232 (S6-23) · HU-13 CA4–CA6 · Protocolo: `ProyectoFinal/docs/apuntes/2026-11-14-foto-perfil-avatar.md`.

## Qué se hizo

- **V10** `usuario_avatar` (1:1 con `usuario`): color, paleta, tipo, versión de la foto, blob vigente, sha256 y si el SVG ya está en db21. Backfill en SQL con el mismo color que Java y el frontend.
- **Creación:** `Usuario` extiende `AbstractAggregateRoot` y registra `UsuarioCreado` en su fábrica. Al guardarlo, Spring Data publica el evento: `AvatarServicio` inserta la fila en la misma transacción y, tras el commit, sube el SVG **en otro hilo, con el `TaskExecutor` de Spring Boot** (en `AFTER_COMMIT` una escritura todavía se uniría a la transacción ya confirmada y no se guardaría). Cubre registro, `POST /admin/usuarios` y el administrador inicial sin tocar sus servicios.
- **Reconciliador** (`@Scheduled`, 5 min, lotes de 50): sube los SVG pendientes (db21 caído o backfill).
- **Foto:** el navegador la recorta. `ProcesadorFoto` solo acepta PNG 256 × 256 ≤ 256 KB con esquinas transparentes, vuelve a enmascarar y reescribe desde los píxeles; semáforo de 2.
- **db21:** `AzureBlobAlmacenAvatares` (REST con `RestClient` + SAS, URI ya codificada para no re-escapar la firma, `If-None-Match: *`, sin SDK de Azure).
- SonarCloud marcó *Reliability E* en la primera versión: un `ExecutorService` y un `HttpClient` propios que nunca se cerraban. Se reemplazaron por el `TaskExecutor` de Spring Boot y `RestClient`; se repitió la prueba contra Azure real. Después marcó S2229 (llamadas internas con `@Transactional` incompatibles): `subirPredeterminado` ya no abre transacción y todos usan un ayudante privado.
- **Cuidado al arrancar:** con `@EnableScheduling` (outbox encendido, como en producción) existen `applicationTaskExecutor` y `taskScheduler`; sin `@Qualifier("applicationTaskExecutor")` ms01 no arranca. Se detectó en la prueba real con el planificador activo, no en las unitarias.
- **Permisos de `GET /usuarios/{id}/avatar`:** propio, administrador, cualquiera si el dueño es comisionista, comisionista con asociación vigente en ms12 (`AsociacionesMs12`, 500 ms, caché 60 s en memoria, falla cerrado).
- El SVG se genera al vuelo para servirlo (es determinista); la foto se lee de db21.

## Decisiones

- `color`/`sha256` en `VARCHAR`: con `CHAR(n)` Hibernate (`ddl-auto=validate`) espera `varchar` y ms01 no arrancaría.
- Caché de ms12 en memoria y no en db04: ms01 no tiene conexión a db04 y el dato es barato.

## Verificación

- `make calidad`: 310 pruebas, Checkstyle y PMD sin violaciones, cobertura de líneas 94,6 %.
- PostgreSQL 16 real: V1–V9, dos usuarios sembrados, V10 → backfill `#6E6E00` y `#4A64AE` (iguales a Java y frontend); Hibernate valida; el administrador inicial recibió su avatar por el evento.
- Azure real (SAS temporal de 30 min sin IP; la de producción solo vale desde la VM): JPG → 415, PNG 300 × 300 → 422, PNG circular → 200 `v=f1`, segunda → `v=f2` y `foto-v1` borrada, foto leída 256 × 256 RGBA con esquinas y hueco interior transparentes, DELETE → ícono; reconciliador subió 3 SVG; un registro nuevo subió su SVG tras el commit. Blobs de prueba borrados.
- Postman completo con ms08 simulado: 151 peticiones, 214 aserciones, 0 fallos (la subida da 503 sin db21, como se espera).
