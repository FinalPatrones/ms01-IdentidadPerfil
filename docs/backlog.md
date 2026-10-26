# Backlog — ms01 Identidad y Perfil

Tareas propias de este repositorio. Las globales y de interoperabilidad están en `ProyectoFinal/backlog.md`.

Estados: `[ ]` pendiente · `[~]` en curso · `[x]` hecho (con fecha).

## Hecho

- [x] 25-oct · Modelo de identidad en 3FN con Flyway (usuario, rol, usuario_rol, estado_usuario, outbox) — S3-04 (sin intereses).
- [x] 25-oct · `POST /auth/registro` y `UsuarioRegistrado` en el outbox — S3-05 (falta publicarlo).
- [x] 25-oct · `POST /auth/login` + `POST /auth/mfa/verificar` con código en db05 y envío por ms08 — S3-07, S3-08.
- [x] 25-oct · JWT RS256, `GET /.well-known/jwks.json` y `GET /auth/verificar` para `auth_request`.
- [x] 25-oct · Checkstyle + PMD + JaCoCo en `mvn verify`; colección Postman.

## Pendiente

- [ ] Generar la llave RSA y la pimienta MFA y guardarlas en Infisical (`/ms01`, Production): `MS01_JWT_LLAVE_PRIVADA`, `MS01_MFA_PIMIENTA`. Sin ellas cada reinicio invalida tokens y códigos.
- [ ] Publicador del outbox hacia inf02 (`/critico`, exchange `acciones.eventos`) con publisher confirms — depende de S3-03.
- [ ] Intereses de mercado y sector en el registro y `GET/PUT /usuarios/me/intereses` (S3-04, HU-09).
- [ ] `POST /auth/mfa/reenviar` con límite de reenvíos.
- [ ] `POST /auth/token/refrescar` (refresh token rotativo) y `POST /auth/logout` con `jwt:deny:{jti}` en db05; consultar la lista en `/auth/verificar`.
- [ ] Administración de usuarios internos, roles y estado (`/admin/usuarios…`) — S3-09.
- [ ] Consumir `UsuarioRestringido`, `RestriccionLevantada`, `SuscripcionActivada/Cancelada`, `CuentaBrokerCreada` (inbox con `event_id`).
- [ ] Limitar intentos de login por correo/IP (además del rate limit de inf01).
- [ ] Revisar la prueba `contextLoads` con Testcontainers si el equipo decide tener integración también en JUnit.
- [ ] Agregar `./mvnw verify` al workflow antes del despliegue (hoy el CD construye con `-DskipTests`).
