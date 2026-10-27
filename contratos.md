# Contratos — ms01 Identidad y Perfil

> **Estado: borrador.** Solo se enuncian los endpoints y eventos que debe tener el servicio. Los esquemas de petición y respuesta, los códigos de error y el versionado se definirán durante el desarrollo.

**Convenciones de rutas**

- Las rutas públicas se exponen como `/api/<ruta>` a través de inf01 (Nginx) y requieren el JWT emitido por ms01, salvo las de autenticación previas al token.
- `/interno/*` solo existe en la red `backend`; nunca se publica en inf01.
- `/webhooks/*` es pública, sin JWT, y se valida con la firma del proveedor.

## Endpoints REST

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/auth/registro` | Público | Crea el usuario con su perfil inicial, intereses y nivel; publica `UsuarioRegistrado`. |
| POST | `/auth/login` | Público | Valida credenciales y solicita el envío del código MFA. |
| POST | `/auth/mfa/verificar` | Público | Valida el código y entrega access token y refresh token. |
| POST | `/auth/mfa/reenviar` | Público | Reenvía el código, con límite de intentos. |
| POST | `/auth/token/refrescar` | Refresh token | Rota el refresh token y entrega un access token nuevo. |
| POST | `/auth/logout` | JWT | Revoca el token actual. |
| GET | `/auth/verificar` | Gateway (inf01) | Subpetición `auth_request`: valida firma, expiración y revocación del token. |
| GET | `/.well-known/jwks.json` | Público | Llaves públicas para validar los JWT. |
| GET, PATCH | `/usuarios/me` | JWT | Consulta o actualiza los datos personales. |
| GET, PUT | `/usuarios/me/intereses` | JWT | Intereses de mercado y sector. |
| GET, PUT | `/usuarios/me/preferencias/notificaciones` | JWT | Eventos a notificar y canales (SMS, correo, WhatsApp). |
| GET, PUT | `/usuarios/me/preferencias/visualizacion` | JWT | Tipo de vista, orden y ocultamiento de activos de menor peso. |
| GET, PUT | `/usuarios/me/preferencias/operaciones` | JWT | Tipo de orden por defecto, límite diario y doble autorización. |
| GET | `/admin/usuarios` | JWT · administrador | Listado de usuarios con filtros. |
| PATCH | `/admin/usuarios/{id}/roles` | JWT · administrador | Asigna o retira roles. |
| PATCH | `/admin/usuarios/{id}/estado` | JWT · administrador | Cambia el estado: activo u Operaciones Restringidas. |

### Esquemas implementados (25-oct-2026)

Los errores siguen RFC 9457 (`application/problem+json`, con `detail`).

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `POST /auth/registro` | `{ nombre, apellido, correo, telefono (E.164), contrasena (10–72, letras y números) }` | 201 `{ id, correo, nombre, apellido, roles: ["INVERSIONISTA"], estado: "ACTIVO", creadoEn }` · 400 con `errores` por campo · 409 correo repetido (sin distinguir mayúsculas). |
| `POST /auth/login` | `{ correo, contrasena }` | 202 `{ canal: "sms" \| "whatsapp" (MS01_MFA_CANAL), destino: "+57******4567", expiraEn: 300 }` · 401 (mismo mensaje si el correo no existe) · 503 si ms08 no pudo enviar. |
| `POST /auth/mfa/verificar` | `{ correo, codigo (6 dígitos) }` | 200 `{ accessToken, tokenType: "Bearer", expiraEn: 900 }` · 401 código incorrecto con `intentosRestantes`, o vencido/inexistente · 429 al agotar los intentos (el código se invalida). |
| `GET /auth/verificar` | Cabecera `Authorization: Bearer …` | 204 con `X-Usuario-Id`, `X-Usuario-Roles` (separados por coma), `X-Usuario-Estado` · 401 si falta, está vencido, alterado o es de otro emisor. |
| `GET /.well-known/jwks.json` | — | 200 con la llave pública RSA (`kty`, `kid`, `n`, `e`). |

**Access token (JWT RS256):** `iss` = `MS01_JWT_EMISOR`, `sub` = id del usuario, `jti`, `iat`, `exp`, `roles` (lista), `estado`, `nombre` (nombre y apellido, para mostrar). La cabecera lleva `kid` = huella de la llave.

**Evento `UsuarioRegistrado`** (outbox, aún sin publicador): `{ eventId, tipo, ocurridoEn, usuarioId, correo, nombre, apellido, telefono, roles }`. Nunca incluye la contraseña.

Pendientes del contrato: `/auth/mfa/reenviar`, `/auth/token/refrescar`, `/auth/logout` y la consulta de `jwt:deny:{jti}` en `/auth/verificar`.

## Llamadas síncronas a otros servicios

| Destino | Interfaz | Motivo |
|---|---|---|
| ms08 | `POST /interno/envios/mfa` | Envío inmediato del código MFA; no pasa por el bus. |

## Eventos publicados (RabbitMQ, con outbox)

| Evento | Canal | Consumidores |
|---|---|---|
| `UsuarioRegistrado` | `/critico` → `/soporte` | ms05, ms08, ms09, ms10 |
| `PreferenciasActualizadas` | `/soporte` | ms08, ms10 |
| `UsuarioEstadoCambiado` | `/critico` → `/soporte` | ms04, ms09, ms13 |

## Eventos consumidos

| Evento | Publicador | Efecto en ms01 |
|---|---|---|
| `UsuarioRestringido` | ms09 | Pasa el usuario a Operaciones Restringidas y revoca sus tokens. |
| `RestriccionLevantada` | ms09 | Devuelve el usuario a activo. |
| `SuscripcionActivada` | ms11 | Marca al usuario como premium en el token. |
| `SuscripcionCancelada` | ms11 | Retira la marca premium. |
| `CuentaBrokerCreada` | ms05 | Registra que el usuario ya tiene cuenta en el broker. |
