# 25-oct-2026 · Registro, login con MFA y JWT

Rama: `feat/ms01/autenticacion/registro-login-mfa-jwt` · Tareas S3-04, S3-05 (parcial: falta publicar), S3-07, S3-08 (HU-06, HU-07, HU-10 · RF-01, RF-03 · CU-01, CU-08).

## Decisiones

1. **Capas, no hexagonal.** El catálogo reserva puertos y adaptadores para ms03/ms04/ms05/ms11; ms01 queda en capas (`web` → `servicio` → `repositorio`/`mfa`/`jwt`). Solo `AlmacenMfa` y `EnvioMfa` son interfaces, para poder probar el servicio sin Redis ni ms08.
2. **JWT con `spring-security-oauth2-jose` (Nimbus), no Spring Authorization Server.** El README preveía Authorization Server; para emitir un access token propio y publicar el JWKS basta `NimbusJwtEncoder`/`NimbusJwtDecoder`, con mucho menos configuración. Si más adelante se necesita OAuth2/OIDC completo (clientes externos), se revisa.
3. **RS256 y `kid` = huella (RFC 7638) de la llave.** La llave viene de `MS01_JWT_LLAVE_PRIVADA` (PEM PKCS#8, acepta `\n` escapados como los guarda un `.env` o Infisical). Si falta, se genera una temporal y se avisa en el log.
4. **`/auth/verificar` para `auth_request` de inf01 (PV-06).** Responde 204 con `X-Usuario-Id`, `X-Usuario-Roles` y `X-Usuario-Estado`, que Nginx puede reenviar. Los demás servicios también pueden validar con el JWKS.
5. **Login en dos pasos.** `POST /auth/login` responde 202 sin token; el token solo sale de `POST /auth/mfa/verificar`. El segundo paso se identifica con el correo (no con un id de desafío): el código es de un solo uso, dura 5 minutos y tiene 5 intentos.
6. **Código MFA como HMAC-SHA256 con pimienta** (`MS01_MFA_PIMIENTA`), no como hash simple: 6 dígitos son un millón de opciones y un SHA-256 sin secreto se invierte en milisegundos si alguien lee db05. Comparación en tiempo constante.
7. **Llaves de db05 del catálogo:** `mfa:{userId}` (hash, TTL = vigencia) y `mfa:intentos:{userId}` (vence con el código). Un login nuevo reemplaza el código y reinicia intentos. Al agotar intentos se borra el código → 429.
8. **Sin enumeración de usuarios:** correo inexistente y contraseña incorrecta dan el mismo 401 y el mismo mensaje; con correo inexistente igual se ejecuta BCrypt contra un hash de relleno.
9. **Si ms08 falla, se borra el código** y se responde 503, para no dejar un código vivo que nadie recibió.
10. **3FN:** `usuario`, `rol`, `usuario_rol`, `estado_usuario` (catálogo) y `outbox`. Correo único sin distinguir mayúsculas (índice sobre `lower(correo)`) y además normalizado al guardar. `CHECK` de E.164 en el teléfono.
11. **Outbox:** `UsuarioRegistrado` se guarda en la misma transacción que el usuario, con `id` = `eventId`. El publicador hacia inf02 es la tarea S3-03 (reutilizable), por eso no se implementó aquí.
12. **Flyway** (`spring-boot-starter-flyway` + `flyway-database-postgresql`) y `ddl-auto=validate`: Hibernate no toca el esquema.
13. **Linters:** Checkstyle (`config/checkstyle.xml`, estilo del esqueleto: 4 espacios, 120 columnas) y PMD 7 (`config/pmd.xml`: buenas prácticas, propensos a error, seguridad, rendimiento). El chequeo del lenguaje es `javac -Xlint:all -Werror`. Todo corre en `./mvnw verify` junto con JaCoCo (umbral 80 % de líneas, DoD).
14. **Pruebas:** unitarias con Mockito y de capa web con `@WebMvcTest` usando la seguridad real (token firmado con la llave del contexto). La integración con PostgreSQL, Redis y ms08 se prueba en Postman, como pide el equipo, en lugar de Testcontainers.

## Correcciones

- Se eliminó `Ms01IdentidadPerfilApplicationTests` (prueba `contextLoads` del esqueleto): con JPA y Redis necesita las bases levantadas. Su función la cubren las pruebas web y la colección Postman.
- `SeguridadConfig` tenía `httpBasic` con el usuario generado por Spring; ahora es una API sin estado con JWT y sin sesión.
- El archivo principal del esqueleto usaba tabulaciones; se pasó a 4 espacios para que Checkstyle lo acepte.
- PMD señaló: excepción que no conservaba la causa (`CorreoYaRegistradoException`), campo con el mismo nombre que un método (JWKS), IP fija en una prueba y un campo de prueba que debía ser local. Corregidos.
- Primer intento de Postman: el `+` del teléfono sin codificar en la query del buzón de ms08 llegaba como espacio (400). Se codifica con `encodeURIComponent`.

## Actualización (misma fecha)

- La pimienta MFA toma `SECRET_APP` (secreto común de las aplicaciones, Infisical `/compartidos`) si no hay `MS01_MFA_PIMIENTA`; inf05 entrega ambas.
- Linters y pruebas: `Makefile` (`make calidad`, `make lint`, `make integracion`) y `.github/workflows/calidad.yml` en los PR hacia `main` (runner de GitHub). `make calidad` volvió a pasar: 50 pruebas, 0 violaciones, cobertura ≥ 80 %.

## Verificación

- `./mvnw verify`: BUILD SUCCESS. 50 pruebas, 0 violaciones de Checkstyle y de PMD, cobertura de líneas 97,2 %.
- Postman contra ms01 real + PostgreSQL 17 + Redis 7 (contenedores temporales) + ms08 simulado: 17 peticiones de la colección (22 contando las del pre-request), 22 aserciones, 0 fallos.
- En la base quedaron el usuario, su rol y `UsuarioRegistrado` en el outbox pendiente, con `eventId` y sin la contraseña.
