# Backlog — ms01 Identidad y Perfil

Tareas propias de este repositorio. Las globales y de interoperabilidad están en `ProyectoFinal/backlog.md`.

Estados: `[ ]` pendiente · `[~]` en curso · `[x]` hecho (con fecha).

## Hecho

- [x] 18-nov · `PreferenciasActualizadas` (E02) con `nivelExperiencia`, y se publica también al cambiar el nivel; para los tipos de usuario del dashboard de la junta (ms10). Rama `feat/ms01/perfil/nivel-en-preferencias`.

- [x] 19-nov · Usuarios sin rol inversionista: el administrador puede quitar INVERSIONISTA (queda al menos un rol) y devolverlo solo a quien tiene perfil de inversionista. Rama `feat/ms01/administracion/roles-sin-inversionista`. Apunte `2026-11-19-roles-sin-inversionista.md`.

- [x] 15-nov · `avatar` en `/interno/comisionistas` y `GET /interno/usuarios/{id}/avatar` para ms12: el catálogo y la cartera muestran la foto que subió el usuario (antes, siempre el ícono).
- [x] 15-nov · **Foto de perfil y avatar de color (AUD-232, S6-23 · HU-13 CA4–CA6).** Migración V10 (`usuario_avatar` + backfill con el color de cada usuario existente), evento de dominio `UsuarioCreado` (registro, admin e inicial), SVG circular subido a db21 tras el commit en hilo propio, reconciliador, `PUT/DELETE /usuarios/me/avatar` (PNG 256 × 256 recortado por el navegador; ms01 valida, vuelve a enmascarar y reescribe sin metadatos), `GET /usuarios/{id}/avatar` con permisos comisionista ↔ cliente (ms12, falla cerrado) y `avatar` en `/usuarios/me`. Rama `feat/ms01/perfil/foto-perfil-avatar`. Apunte `2026-11-15-foto-perfil-avatar.md`.
- [x] 15-nov · `GET /interno/comisionistas` y `/interno/comisionistas/{id}` para el catálogo de ms12 (escenario 6): rol COMISIONISTA, cuenta habilitada y certificación vigente, sin correo ni teléfono. Rama `feat/ms01/asesoria/comisionistas-internos`.
- [x] 14-nov · **Usuarios de prueba sin verificación en dos pasos.** `PATCH /admin/usuarios/{id}/mfa` (`exigido`), columna `usuario.mfa_exento` (V9) y `mfaExento` en la administración. Exento: el login responde 200 con la sesión, el OTP de depósitos y retiros no se envía ni se valida, y una cuenta pendiente de verificación se activa (publica `UsuarioRegistrado`). Al volver a exigirlo se cierran todas sus sesiones. Rama `feat/ms01/identidad/usuarios-sin-2fa`. Apunte `2026-11-14-usuarios-sin-2fa.md`. La colección Postman también se puso al día con `autorizaTratamientoDatos` (V6).
- [x] 12-nov · **Corrección de los datos que rechaza Alpaca** (HU-08 CA3): `CuentaBrokerCreada` con `estado: REJECTED` guarda `motivo`, `campos` e `interno` (migración V8); `GET/PUT /usuarios/me/datos-broker` con el documento enmascarado; el PUT publica `DatosBrokerActualizados` (E34) y deja la cuenta en `CORRECCION_ENVIADA`. Rama `feat/ms01/perfil/correccion-datos-broker`. Apunte `2026-11-12-correccion-datos-broker.md`.
- [ ] Corrección de datos con la cuenta ya ACTIVA (hoy 409): requiere `PATCH /v1/accounts/{id}` en ms05.
- [ ] Cambio de correo y teléfono con verificación (HU-13 CA3).
- [x] 05-nov · Vinculación con Telegram (ext08): enlace de un solo uso, chat en `usuario_telegram`, canal `TELEGRAM` en preferencias, apagable con `TELEGRAM_ACTIVO`. Apunte `2026-11-05-vinculacion-telegram.md`.
- [x] 04-nov · **Código de un solo uso para operaciones sensibles** (S4-02c · AUD-195, apoyo de AUD-218; rama `feat/ms01/identidad/otp-operaciones`, sin commit). `POST /interno/usuarios/{id}/otp` y `…/otp/verificar` para ms06 (depósito y retiro), con el mecanismo del MFA, el código atado a operación + referencia (monto) y consumo atómico. Apunte `docs/apuntes/2026-11-04-otp-operaciones.md`. 216 pruebas (94,6 %) y 15 peticiones nuevas en Postman.
- [x] 02-nov · **Cierre del servicio** (rama `feat/ms01/identidad/sesion-perfil-administracion-eventos`, sin commit). Apunte `docs/apuntes/2026-11-02-sesion-perfil-administracion-eventos.md`:
  - Sesión: refresh token rotativo en cookie HttpOnly con detección de reuso, `POST /auth/token/refrescar`, `POST /auth/logout` con `jwt:deny:{jti}` y versión de sesión (`sv`, `jwt:deny:usuario:{id}`) consultadas en cada validación, incluida `/auth/verificar` (HU-11 CA3).
  - `POST /auth/mfa/reenviar` con 60 s entre envíos (HU-10 CA3); tres intentos por código y bloqueo del login al agotarlos (HU-10 CA2).
  - Límite de contraseñas fallidas por correo (5) y por IP (20) en 15 min, con 429 y `Retry-After` (HU-07 CA2).
  - Recuperación de contraseña con código (`/auth/contrasena/recuperar` y `/restablecer`) y cambio con sesión (`PUT /usuarios/me/contrasena`); ambos cierran todas las sesiones (HU-11 CA2).
  - Estado INACTIVO (no entra ni refresca; HU-07 CA3).
  - `GET/PATCH /usuarios/me`, `GET/PUT /usuarios/me/intereses` (S3-04, HU-09 del registro, HU-13 CA1 en parte).
  - Preferencias de notificación (S5-01 · HU-12 CA1 y CA2), visualización (HU-15) y operación (HU-14), con `GET /interno/usuarios/{id}/preferencias/operaciones` para ms04.
  - Administración de usuarios internos, roles, estado y certificación del comisionista (S3-09 · HU-09); 403 en problem+json con log de auditoría; primer administrador por variable de entorno.
  - Consumo de `UsuarioRestringido`, `RestriccionLevantada`, `SuscripcionActivada/Cancelada` y `CuentaBrokerCreada` con inbox; claim `premium` en el token.
  - Publicación de `UsuarioEstadoCambiado` (E03) en `/critico` y de `PreferenciasActualizadas` (E02) en `/soporte` (outbox enrutado por vhost).
  - Cifrado en reposo del número de documento (AES-256-GCM + huella HMAC; migraciones V3–V5, la V4 en Java).
  - 198 pruebas unitarias (cobertura de líneas 94 %) y 100 peticiones de Postman (150 aserciones).
- [x] 27-oct · Código de verificación y MFA **por correo** (`MS01_MFA_CANAL=correo`, ahora el valor por defecto): va a la dirección del usuario por ms08 → Resend. SMS y WhatsApp siguen disponibles y van al teléfono.
- [x] 27-oct · Llave RSA en Infisical (`/ms01`, `MS01_JWT_LLAVE_PRIVADA`), según el backlog global.
- [x] 27-oct · Documentación OpenAPI con springdoc 3.1.1: `/docs/openapi.json` y Swagger UI en `/docs/`; publicada por inf01 como `/ms01/docs/` solo por la IP (convención §10).
- [x] 27-oct · Registro con los datos que exige el bróker (V2, 3FN), perfil con nivel e intereses, firma del acuerdo con IP de `X-Real-IP`, documento único — S3-05, S3-04 (intereses).
- [x] 27-oct · Verificación del teléfono antes de activar la cuenta (`/auth/registro/verificar`, `/auth/registro/reenviar` con límite `mfa:envios:{userId}`); login bloqueado para cuentas pendientes — HU-06 CA2.
- [x] 27-oct · `GET /interno/usuarios/{id}/datos-broker` para ms05.
- [x] 27-oct · Publicador del outbox hacia inf02 (`/critico`, `acciones.eventos`) con publisher confirms y `FOR UPDATE SKIP LOCKED`; sobre v1 (`version`, `productor`) — S3-03 (plantilla Java), S3-05.
- [x] 26-oct · Canal del MFA configurable (`MS01_MFA_CANAL`) y claim `nombre` en el token.
- [x] 26-oct · Apunte de datos mínimos del registro para la cuenta en el bróker.
- [x] 25-oct · Modelo de identidad en 3FN con Flyway (usuario, rol, usuario_rol, estado_usuario, outbox) — S3-04 (sin intereses).
- [x] 25-oct · `POST /auth/registro` y `UsuarioRegistrado` en el outbox — S3-05 (publicado desde el 27-oct).
- [x] 25-oct · `POST /auth/login` + `POST /auth/mfa/verificar` con código en db05 y envío por ms08 — S3-07, S3-08.
- [x] 25-oct · JWT RS256, `GET /.well-known/jwks.json` y `GET /auth/verificar` para `auth_request`.
- [x] 25-oct · Checkstyle + PMD + JaCoCo en `mvn verify`; colección Postman.
- [x] 25-oct · `Makefile` (`make calidad`) y `.github/workflows/calidad.yml` en los PR hacia `main`.
- [x] 02-nov · Correcciones de SonarQube: `UPDATE` de V3 con `WHERE`, `SecureRandom` reutilizado en `AdministradorInicial` y `@Bean(RECUPERACION)` sin `@Qualifier` (apunte `2026-11-02-correcciones-sonarqube.md`).
- [x] 08-nov · `GET /interno/usuarios/{id}/contacto` para ms08 (avisos por el canal preferido, S5-02 · AUD-157). Apunte `2026-11-08-contacto-interno-ms08.md`.

- [x] 25-nov · `GET /interno/usuarios/contactos?rol=` para que ms08 avise al personal interno de anomalías y casos de fraude (S7-08, AUD-312). Rama `feat/ms01/notificaciones/contactos-por-rol`.

## Pendiente

- [ ] AUD-232: `avatar` en `/admin/usuarios`; borrar `usuarios/{id}/` en db21 al anonimizar (habeas data); barrido semanal de blobs huérfanos.


- [ ] Infisical `/ms01`: `MS01_ADMIN_INICIAL_CORREO` y `MS01_ADMIN_INICIAL_TELEFONO` para crear el primer administrador en la VPS (el asistente no puede escribir en Infisical).
- [ ] Corrección de datos del bróker tras un rechazo y evento `DatosIdentificacionActualizados` (HU-08 CA3; aprobado dejarlo para después). Necesita el contrato del evento y que ms05 lo consuma.
- [ ] Cambio de correo o teléfono con código en el canal nuevo, aviso al anterior y evento (HU-13 CA3); historial de la versión anterior de los datos personales (HU-13 CA1). Si cambia un dato del bróker, actualizarlo en Alpaca vía ms05 (HU-13 CA2).
- [ ] Canal del MFA por usuario con verificación en el canal nuevo (HU-12 CA3). Hoy el canal es global (`MS01_MFA_CANAL`); tiene sentido cuando Twilio deje de ser Trial (PV-05).
- [ ] Reenvío del código por el canal alterno (HU-10 CA3, segunda parte).
- [~] Segundo factor para operaciones sensibles (HU-10 CA4): depósito y retiro hechos el 04-nov. Faltan la orden grande (ms04, `umbralDobleAutUsd` de las preferencias de operación) y el cambio de canal; basta con sumar el valor a `OperacionSensible`.
- [ ] El mensaje de ms08 para el código de operación es el mismo del login ("tu código de verificación"). Pedir a ms08 un texto que diga la operación y el monto (campo opcional en `/interno/envios/mfa`).
- [ ] HU-11 CA1 pide un **enlace** de un solo uso más OTP; se implementó con código (el frontend no tiene la ruta del enlace). Revisar con el equipo de requerimientos.
- [ ] Purga programada de `refresh_token` vencidos o revocados e `inbox` viejo.
- [ ] Si el cliente exige SMS: `MS01_MFA_CANAL=sms` cuando la cuenta de Twilio deje de ser Trial y tenga número (PV-05). Con el correo, el teléfono queda registrado pero sin verificar.
- [ ] Revisar la prueba `contextLoads` con Testcontainers si el equipo decide tener integración también en JUnit.
