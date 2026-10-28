# Contratos — ms01 Identidad y Perfil

> **Estado: borrador.** Solo se enuncian los endpoints y eventos que debe tener el servicio. Los esquemas de petición y respuesta, los códigos de error y el versionado se definirán durante el desarrollo.

**Convenciones de rutas**

- Las rutas públicas se exponen como `/api/<ruta>` a través de inf01 (Nginx) y requieren el JWT emitido por ms01, salvo las de autenticación previas al token.
- `/interno/*` solo existe en la red `backend`; nunca se publica en inf01.
- `/webhooks/*` es pública, sin JWT, y se valida con la firma del proveedor.

## Endpoints REST

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/auth/registro` | Público | Crea el usuario sin verificar con los datos del bróker, perfil, intereses y la firma del acuerdo; envía el código al teléfono. |
| POST | `/auth/registro/verificar` | Público | Valida el código, activa la cuenta y publica `UsuarioRegistrado`. |
| POST | `/auth/registro/reenviar` | Público | Reenvía el código de verificación, con límite por ventana. |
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
| GET | `/interno/usuarios/{id}/datos-broker` | Red backend (ms05) | Identificación, dirección, declaraciones, origen de fondos y acuerdos firmados para abrir la cuenta en el bróker. |

### Esquemas implementados (25 y 27 oct 2026)

La especificación OpenAPI se genera desde el código: `GET /docs/openapi.json` y Swagger UI en `/docs/` (en la VPS, `http://<IP pública>/ms01/docs/`; el dominio no la publica). Este documento sigue siendo el contrato acordado.

Los errores siguen RFC 9457 (`application/problem+json`, con `detail`). Los 400 traen `errores` por campo; en los objetos anidados la llave es la ruta (`identificacion.fechaNacimiento`, `origenFondos[0]`).

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `POST /auth/registro` | Ver abajo. | 201 `{ id, correo, nombre, apellido, roles: ["INVERSIONISTA"], estado: "PENDIENTE_VERIFICACION", creadoEn, verificacion: { canal, destino: "an***@ejemplo.com" (o "+57******4567" con sms/whatsapp), expiraEn: 300, enviado } }` · 400 con `errores` (incluye menor de 18 años) · 409 correo repetido (sin distinguir mayúsculas) o documento repetido. Si ms08 falla, igual 201 con `enviado: false`: el usuario pide un reenvío. |
| `POST /auth/registro/verificar` | `{ correo, codigo (6 dígitos) }` | 200 con el mismo cuerpo del registro, `estado: "ACTIVO"` y sin `verificacion`; deja `UsuarioRegistrado` en el outbox · 401 código incorrecto con `intentosRestantes`, o vencido/ya usado/cuenta ya activa · 429 al agotar los intentos. |
| `POST /auth/registro/reenviar` | `{ correo }` | 202 sin cuerpo, exista o no el correo (no revela cuáles están registrados) · 429 si se superan `MS01_REGISTRO_ENVIOS_MAXIMOS` envíos en `MS01_REGISTRO_VENTANA_ENVIOS` · 503 si ms08 no pudo enviar. |
| `POST /auth/login` | `{ correo, contrasena }` | 202 `{ canal: "correo" \| "sms" \| "whatsapp" (MS01_MFA_CANAL, por defecto correo), destino: "an***@ejemplo.com" \| "+57******4567", expiraEn: 300 }` · 401 (mismo mensaje si el correo no existe) · 403 contraseña correcta pero cuenta sin verificar · 503 si ms08 no pudo enviar. |
| `POST /auth/mfa/verificar` | `{ correo, codigo (6 dígitos) }` | 200 `{ accessToken, tokenType: "Bearer", expiraEn: 900 }` · 401 código incorrecto con `intentosRestantes`, o vencido/inexistente (también si la cuenta está sin verificar) · 429 al agotar los intentos (el código se invalida). |
| `GET /auth/verificar` | Cabecera `Authorization: Bearer …` | 204 con `X-Usuario-Id`, `X-Usuario-Roles` (separados por coma), `X-Usuario-Estado` · 401 si falta, está vencido, alterado o es de otro emisor. |
| `GET /.well-known/jwks.json` | — | 200 con la llave pública RSA (`kty`, `kid`, `n`, `e`). |
| `GET /interno/usuarios/{id}/datos-broker` | — (red backend, sin JWT; inf01 responde 404 a `/interno/`) | 200 `{ usuarioId, estado, contacto: { correo, telefono, direccion: { linea, ciudad, departamento, codigoPostal, pais } }, identidad: { nombre, apellido, fechaNacimiento, tipoDocumento, numeroDocumento, paisCiudadania, paisNacimiento, paisResidenciaFiscal, origenFondos[] }, declaraciones: { personaControl, afiliadoBolsaFinra, politicamenteExpuesto, familiarExpuesto }, acuerdos: [{ acuerdo, version, firmadoEn, ip }] }` · 404 si no existe. Nombres del dominio: ms05 los traduce a la Broker API. |

**Cuerpo de `POST /auth/registro`** (UI-PUB-02):

```json
{
  "nombre": "Ana", "apellido": "Pérez", "correo": "ana@ejemplo.com",
  "telefono": "+573001234567", "contrasena": "Secreta123",
  "identificacion": { "tipoDocumento": "CC", "numeroDocumento": "1012345678", "fechaNacimiento": "1998-04-12",
    "paisCiudadania": "COL", "paisNacimiento": "COL", "paisResidenciaFiscal": "COL" },
  "direccion": { "linea": "Calle 40 # 8-50", "ciudad": "Bogotá", "departamento": "Cundinamarca",
    "codigoPostal": "110231", "pais": "COL" },
  "origenFondos": ["EMPLEO", "AHORROS"],
  "declaraciones": { "personaControl": false, "afiliadoBolsaFinra": false,
    "politicamenteExpuesto": false, "familiarExpuesto": false },
  "perfil": { "nivelExperiencia": "PRINCIPIANTE", "interesesMercado": ["NASDAQ"], "interesesSector": ["TECNOLOGIA"] },
  "aceptaAcuerdoCliente": true
}
```

| Campo | Regla |
|---|---|
| `contrasena` | 10–72 caracteres, letras y números. |
| `identificacion.tipoDocumento` | `CC` · `CE` · `PASAPORTE`. El par tipo + número es único (409). |
| `identificacion.numeroDocumento` | 4–20 letras, números o `-`. |
| `identificacion.fechaNacimiento` | En el pasado y 18 años o más (`ms01.registro.edad-minima`). |
| Países | ISO 3166-1 alfa-3 en mayúsculas (`COL`, `USA`). |
| `origenFondos` | 1–6 de `EMPLEO` · `AHORROS` · `INVERSIONES` · `HERENCIA` · `NEGOCIO` · `FAMILIA`. |
| `declaraciones.*` | Obligatorias (`true`/`false`; `null` no cuenta como "no"). |
| `perfil.nivelExperiencia` | `PRINCIPIANTE` · `INTERMEDIO` · `AVANZADO`. |
| `perfil.interesesSector` | 1–20 códigos de sector de ms02 (`^[A-Z][A-Z0-9_]{1,29}$`). `interesesMercado`: 0–10 códigos de mercado. |
| `aceptaAcuerdoCliente` | Debe ser `true`. La versión (`MS01_VERSION_ACUERDO_CLIENTE`), la fecha y la IP las pone el servidor; la IP sale de `X-Real-IP` (inf01). |

**Access token (JWT RS256):** `iss` = `MS01_JWT_EMISOR`, `sub` = id del usuario, `jti`, `iat`, `exp`, `roles` (lista), `estado`, `nombre` (nombre y apellido, para mostrar). La cabecera lleva `kid` = huella de la llave.

**Evento `UsuarioRegistrado`** (contrato E01 de `ProyectoFinal/docs/arquitectura/contratos-eventos.md`): se escribe en el outbox **al verificar el teléfono**, no al registrarse, y un publicador lo envía a `/critico` → `acciones.eventos` con clave `UsuarioRegistrado` y publisher confirms. Cuerpo: `{ eventId, tipo, version: 1, productor: "ms01", ocurridoEn, usuarioId, correo, nombre, apellido, telefono, roles }`. Propiedades AMQP: `message_id` = `eventId`, `type`, `content_type: application/json`, persistente, `app_id: ms01`. Nunca incluye la contraseña ni los datos del bróker. Entrega al menos una vez: si inf02 no confirma, el lote se reenvía con el mismo `eventId`.

Pendientes del contrato: `/auth/mfa/reenviar`, `/auth/token/refrescar`, `/auth/logout` y la consulta de `jwt:deny:{jti}` en `/auth/verificar`; corrección de datos del bróker con `DatosIdentificacionActualizados`.

## Llamadas síncronas a otros servicios

| Destino | Interfaz | Motivo |
|---|---|---|
| ms08 | `POST /interno/envios/mfa` | Envío inmediato del código MFA y del código de verificación del registro; no pasa por el bus. |

Expuestas a otros servicios (red backend):

| Consumidor | Interfaz | Motivo |
|---|---|---|
| ms05 | `GET /interno/usuarios/{id}/datos-broker` | Datos personales para abrir la cuenta en Alpaca; no viajan en `UsuarioRegistrado` porque el evento se copia a `/soporte`. |

## Eventos publicados (RabbitMQ, con outbox)

| Evento | Canal | Consumidores |
|---|---|---|
| `UsuarioRegistrado` | `/critico` → `/soporte` | ms05, ms08, ms09, ms10 |
| `PreferenciasActualizadas` | `/soporte` (pendiente: el publicador solo apunta a `/critico`) | ms08, ms10 |
| `UsuarioEstadoCambiado` | `/critico` → `/soporte` | ms04, ms09, ms13 |

## Eventos consumidos

| Evento | Publicador | Efecto en ms01 |
|---|---|---|
| `UsuarioRestringido` | ms09 | Pasa el usuario a Operaciones Restringidas y revoca sus tokens. |
| `RestriccionLevantada` | ms09 | Devuelve el usuario a activo. |
| `SuscripcionActivada` | ms11 | Marca al usuario como premium en el token. |
| `SuscripcionCancelada` | ms11 | Retira la marca premium. |
| `CuentaBrokerCreada` | ms05 | Registra que el usuario ya tiene cuenta en el broker. |
