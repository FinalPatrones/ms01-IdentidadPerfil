# Backlog — ms01 Identidad y Perfil

Tareas propias de este repositorio. Las globales y de interoperabilidad están en `ProyectoFinal/backlog.md`.

Estados: `[ ]` pendiente · `[~]` en curso · `[x]` hecho (con fecha).

## Hecho

- [x] 27-oct · Código de verificación y MFA **por correo** (`MS01_MFA_CANAL=correo`, ahora el valor por defecto): va a la dirección del usuario por ms08 → Resend. SMS y WhatsApp siguen disponibles y van al teléfono.
- [x] 27-oct · Documentación OpenAPI con springdoc 3.1.1: `/docs/openapi.json` y Swagger UI en `/docs/`; publicada por inf01 como `/ms01/docs/` solo por la IP (convención §10).
- [x] 27-oct · Registro con los datos que exige el bróker (V2, 3FN), perfil con nivel e intereses, firma del acuerdo con IP de `X-Real-IP`, documento único — S3-05, S3-04 (intereses).
- [x] 27-oct · Verificación del teléfono antes de activar la cuenta (`/auth/registro/verificar`, `/auth/registro/reenviar` con límite `mfa:envios:{userId}`); login bloqueado para cuentas pendientes — HU-06 CA2.
- [x] 27-oct · `GET /interno/usuarios/{id}/datos-broker` para ms05.
- [x] 27-oct · Publicador del outbox hacia inf02 (`/critico`, `acciones.eventos`) con publisher confirms y `FOR UPDATE SKIP LOCKED`; sobre v1 (`version`, `productor`) — S3-03 (plantilla Java), S3-05.
- [x] 26-oct · Apunte de datos mínimos del registro para la cuenta en el bróker.
- [x] 25-oct · Modelo de identidad en 3FN con Flyway (usuario, rol, usuario_rol, estado_usuario, outbox) — S3-04 (sin intereses).
- [x] 25-oct · `POST /auth/registro` y `UsuarioRegistrado` en el outbox — S3-05 (publicado desde el 27-oct).
- [x] 25-oct · `POST /auth/login` + `POST /auth/mfa/verificar` con código en db05 y envío por ms08 — S3-07, S3-08.
- [x] 25-oct · JWT RS256, `GET /.well-known/jwks.json` y `GET /auth/verificar` para `auth_request`.
- [x] 25-oct · Checkstyle + PMD + JaCoCo en `mvn verify`; colección Postman.

## Pendiente

- [ ] Corrección de datos del bróker tras un rechazo y evento `DatosIdentificacionActualizados` (HU-08 CA3; aprobado dejarlo para después).
- [ ] Enrutar el outbox por vhost (`/soporte` para `PreferenciasActualizadas`).
- [ ] Cifrado en reposo del número de documento (`pgcrypto` o llave en Infisical `/ms01`).
- [ ] Si el cliente exige SMS: `MS01_MFA_CANAL=sms` cuando la cuenta de Twilio deje de ser Trial y tenga número (PV-05). Con el correo, el teléfono queda registrado pero sin verificar.

- [ ] Generar la llave RSA y guardarla en Infisical (`/ms01`, Production) como `MS01_JWT_LLAVE_PRIVADA`. Sin ella cada reinicio invalida los tokens. (La pimienta MFA ya sale de `SECRET_APP`.)
- [ ] `GET/PUT /usuarios/me/intereses` (S3-04, HU-09); el registro ya los guarda.
- [ ] `POST /auth/mfa/reenviar` con límite de reenvíos.
- [ ] `POST /auth/token/refrescar` (refresh token rotativo) y `POST /auth/logout` con `jwt:deny:{jti}` en db05; consultar la lista en `/auth/verificar`.
- [ ] Administración de usuarios internos, roles y estado (`/admin/usuarios…`) — S3-09.
- [ ] Consumir `UsuarioRestringido`, `RestriccionLevantada`, `SuscripcionActivada/Cancelada`, `CuentaBrokerCreada` (inbox con `event_id`).
- [ ] Limitar intentos de login por correo/IP (además del rate limit de inf01).
- [ ] Revisar la prueba `contextLoads` con Testcontainers si el equipo decide tener integración también en JUnit.
- [x] 25-oct · `Makefile` (`make calidad`) y `.github/workflows/calidad.yml` en los PR hacia `main`.
- [x] 26-oct · Canal del MFA configurable (`MS01_MFA_CANAL`) y claim `nombre` en el token.
