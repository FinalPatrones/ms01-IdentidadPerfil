# Contratos — ms01 Identidad y Perfil

> **Estado: implementado (2 nov 2026; código de operación el 4 nov).** Todos los endpoints y eventos de este contrato existen en el código; la especificación OpenAPI generada (`/docs/openapi.json`) debe coincidir con él.

**Convenciones de rutas**

- Las rutas públicas se exponen como `/api/<ruta>` a través de inf01 (Nginx) y requieren el JWT emitido por ms01, salvo las de autenticación previas al token.
- `/interno/*` solo existe en la red `backend`; nunca se publica en inf01.
- `/webhooks/*` es pública, sin JWT, y se valida con la firma del proveedor.

## Endpoints REST

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/auth/registro` | Público | Crea el usuario sin verificar con los datos del bróker, perfil, intereses y la firma del acuerdo; envía el código. |
| POST | `/auth/registro/verificar` | Público | Valida el código, activa la cuenta y publica `UsuarioRegistrado`. |
| POST | `/auth/registro/reenviar` | Público | Reenvía el código de verificación, con límite por ventana. |
| POST | `/auth/login` | Público | Valida credenciales y solicita el envío del código MFA. Límite de fallos por correo e IP. |
| POST | `/auth/mfa/verificar` | Público | Valida el código y entrega el access token (cuerpo) y el refresh token (cookie). |
| POST | `/auth/mfa/reenviar` | Público | Reenvía el código de un login en curso: 60 s entre envíos y máximo por ventana. |
| POST | `/auth/token/refrescar` | Cookie `ud_refresh` | Rota el refresh token y entrega un access token nuevo. |
| POST | `/auth/logout` | JWT | Revoca el access token actual y el refresh token de la cookie. |
| POST | `/auth/contrasena/recuperar` | Público | Envía un código de recuperación (no revela si el correo existe). |
| POST | `/auth/contrasena/restablecer` | Público | Cambia la contraseña con el código y cierra todas las sesiones. |
| GET | `/auth/verificar` | Gateway (inf01) | Subpetición `auth_request`: valida firma, expiración y revocación del token. |
| GET | `/.well-known/jwks.json` | Público | Llaves públicas para validar los JWT. |
| GET, PATCH | `/usuarios/me` | JWT | Consulta los datos; el PATCH cambia el nivel bursátil. `perfil.cuentaBrokerRechazo { motivo, campos[], interno }` aparece si Alpaca rechazó la cuenta. |
| GET, PUT | `/usuarios/me/datos-broker` | JWT · inversionista | Datos con que se pidió la cuenta en Alpaca (documento enmascarado: `*******756`), `cuentaBrokerEstado`, `rechazo` y `corregible`. El PUT `{ nombre, apellido, identificacion { tipoDocumento, numeroDocumento (vacío = no cambia), fechaNacimiento, paisCiudadania, paisNacimiento, paisResidenciaFiscal }, direccion { linea, ciudad, departamento, codigoPostal, pais } }` guarda la corrección, deja la cuenta en `CORRECCION_ENVIADA` y publica `DatosBrokerActualizados`. 409 si Alpaca ya abrió la cuenta o el documento es de otro usuario (HU-08 CA3, 12-nov). |
| PUT | `/usuarios/me/contrasena` | JWT | Cambia la contraseña con la actual y cierra todas las sesiones. |
| GET, PUT | `/usuarios/me/intereses` | JWT · inversionista | Intereses de mercado y sector; el PUT publica `PreferenciasActualizadas`. |
| GET, PUT | `/usuarios/me/preferencias/notificaciones` | JWT | Eventos a notificar y canales (EMAIL, SMS, WHATSAPP, TELEGRAM); el PUT publica `PreferenciasActualizadas`. TELEGRAM exige cuenta vinculada (400) y se oculta con el canal apagado. |
| GET, DELETE | `/usuarios/me/telegram` | JWT | Estado `{ activo, vinculado }`; el DELETE desvincula y quita el canal de las preferencias. |
| POST | `/usuarios/me/telegram/enlace` | JWT | `201 { enlace, expiraEnSegundos }`: enlace de un solo uso al bot. 404 con el canal apagado. |
| GET, PUT | `/usuarios/me/preferencias/visualizacion` | JWT | Tipo de vista, orden y ocultamiento de activos de menor peso. |
| GET, PUT | `/usuarios/me/preferencias/operaciones` | JWT | Tipo de orden por defecto, límite diario y doble autorización. |
| PUT, DELETE | `/usuarios/me/avatar` | JWT | **AUD-232 (15-nov).** PUT `multipart/form-data` con `archivo`: PNG de exactamente 256 × 256 px, ≤ 256 KB, recortado en círculo con las esquinas transparentes (el frontend lo arma a partir de PNG, JPG/JPEG o WebP). ms01 lo valida, vuelve a aplicar la máscara y lo escribe de nuevo sin metadatos → 200 `{ tipo, color, url }`. 413 tamaño · 415 no es PNG (bytes mágicos) · 422 otro tamaño, sin recortar o dañado · 429 más de 10 cambios por hora (`Retry-After`) · 503 db21 no disponible o sin credenciales. DELETE → 200 con el avatar predeterminado. |
| GET | `/usuarios/{id}/avatar?v=` | JWT | **AUD-232.** La foto (`image/png`, leída de db21) o el ícono de color (`image/svg+xml`, generado en ms01; lleva `Content-Security-Policy: default-src 'none'`). `Cache-Control: private, max-age=31536000, immutable`, `ETag` y 304 con `If-None-Match`. Ve la propia, el administrador la de todos, todos la de un comisionista y el comisionista la de sus clientes con asociación vigente (ms12); otro caso → 404. |
| GET | `/admin/usuarios` | JWT · administrador | Listado paginado con filtros (rol, estado, texto). |
| GET | `/admin/usuarios/{id}` | JWT · administrador | Detalle con la certificación del comisionista. |
| POST | `/admin/usuarios` | JWT · administrador | Crea un usuario interno (comisionista, administrador, oficial de cumplimiento o junta). |
| PATCH | `/admin/usuarios/{id}/roles` | JWT · administrador | Reemplaza los roles. |
| PATCH | `/admin/usuarios/{id}/estado` | JWT · administrador | ACTIVO, INACTIVO u OPERACIONES_RESTRINGIDAS; publica `UsuarioEstadoCambiado`. |
| PATCH | `/admin/usuarios/{id}/mfa` | JWT · administrador | Apaga o vuelve a exigir la verificación en dos pasos (usuarios de prueba). |
| GET | `/interno/usuarios/{id}/datos-broker` | Red backend (ms05) | Identificación, dirección, declaraciones, origen de fondos y acuerdos firmados para abrir la cuenta en el bróker. |
| GET | `/interno/comisionistas` · `/interno/comisionistas/{id}` | Red backend (ms12) | **15-nov:** comisionistas habilitados (ACTIVO u OPERACIONES_RESTRINGIDAS) con certificación vigente: `{ id, nombre, apellido, estado, certificacion: { numero, entidad, vigenteHasta }, desde, avatar: { tipo, color, url } }`; 404 si no está. Sin correo ni teléfono. |
| GET | `/interno/usuarios/{id}/avatar` | Red backend (ms12) | **15-nov:** `{ tipo: PREDETERMINADO\|FOTO, color, url }` del usuario; 404 si no existe. La imagen la pide el frontend con el JWT de quien mira (`GET /usuarios/{id}/avatar` decide si puede verla). |
| GET | `/interno/usuarios/{id}/preferencias/operaciones` | Red backend (ms04) | Preferencias de operación del usuario (las predeterminadas si nunca las guardó). |
| POST | `/interno/telegram/vinculos` | Red backend (ms08) | `{ token, chatId }` del bot. 204, 404 (token inválido o usado, o canal apagado) o 409 (chat de otro usuario). |
| GET | `/interno/usuarios/{id}/telegram` | Red backend (ms08) | `{ chatId }` o 404 si no hay vínculo. Dato personal: no registrar. |
| GET | `/interno/usuarios/{id}/contacto` | Red backend (ms08) | `{ usuarioId, nombre, correo, telefono }` o 404. Para los avisos por el canal preferido cuando ms08 no tiene el contacto de `UsuarioRegistrado`. Dato personal: no registrar. |
| POST | `/interno/usuarios/{id}/otp` | Red backend (ms06) | Envía un código de un solo uso para una operación sensible (depósito o retiro), atado a una referencia. |
| POST | `/interno/usuarios/{id}/otp/verificar` | Red backend (ms06) | Valida y consume el código de la operación. |

### Esquemas implementados (25 y 27 oct, 2 nov 2026)

La especificación OpenAPI se genera desde el código: `GET /docs/openapi.json` y Swagger UI en `/docs/` (en la VPS, `http://<IP pública>/ms01/docs/`; el dominio no la publica). Este documento sigue siendo el contrato acordado.

Los errores siguen RFC 9457 (`application/problem+json`, con `detail`). Los 400 traen `errores` por campo; en los objetos anidados la llave es la ruta (`identificacion.fechaNacimiento`, `origenFondos[0]`). Los 429 traen la cabecera `Retry-After` (segundos) y la propiedad `reintentarEn`. Un 403 por rol queda en el log de auditoría (`auditoria`).

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `POST /auth/registro` | Ver abajo. | 201 `{ id, correo, nombre, apellido, roles: ["INVERSIONISTA"], estado: "PENDIENTE_VERIFICACION", creadoEn, verificacion: { canal, destino: "an***@ejemplo.com" (o "+57******4567" con sms/whatsapp), expiraEn: 300, enviado } }` · 400 con `errores` (incluye menor de 18 años) · 409 correo repetido (sin distinguir mayúsculas) o documento repetido. Si ms08 falla, igual 201 con `enviado: false`: el usuario pide un reenvío. |
| `POST /auth/registro/verificar` | `{ correo, codigo (6 dígitos) }` | 200 con el mismo cuerpo del registro, `estado: "ACTIVO"` y sin `verificacion`; deja `UsuarioRegistrado` en el outbox · 401 código incorrecto con `intentosRestantes`, o vencido/ya usado/cuenta ya activa · 429 al agotar los intentos. |
| `POST /auth/registro/reenviar` | `{ correo }` | 202 sin cuerpo, exista o no el correo (no revela cuáles están registrados) · 429 si se superan `MS01_REGISTRO_ENVIOS_MAXIMOS` envíos en `MS01_REGISTRO_VENTANA_ENVIOS` · 503 si ms08 no pudo enviar. |
| `POST /auth/login` | `{ correo, contrasena }` | 202 `{ canal: "correo" \| "sms" \| "whatsapp" (MS01_MFA_CANAL, por defecto correo), destino: "an***@ejemplo.com" \| "+57******4567", expiraEn: 300 }` · 401 (mismo mensaje si el correo no existe; suma un fallo por correo y por IP) · 403 contraseña correcta pero cuenta sin verificar o INACTIVO · 429 bloqueado (5 fallos por correo o 20 por IP en 15 min, o códigos MFA agotados) · 503 si ms08 no pudo enviar. Una cuenta OPERACIONES_RESTRINGIDAS sí entra (HU-07 CA3). Usuario de prueba con el MFA apagado (`mfaExento`): 200 con el access token y la cookie `ud_refresh`, como `/auth/mfa/verificar`. |
| `POST /auth/mfa/verificar` | `{ correo, codigo (6 dígitos) }` | 200 `{ accessToken, tokenType: "Bearer", expiraEn: 900 }` y `Set-Cookie: ud_refresh=…; Path=/api/auth; Max-Age=604800; HttpOnly; Secure; SameSite=Strict` · 401 código incorrecto con `intentosRestantes`, o vencido/inexistente (también si la cuenta está sin verificar o inactiva) · 429 al tercer intento fallido: el código se invalida y el login queda bloqueado 15 min. |
| `POST /auth/mfa/reenviar` | `{ correo }` | 202 sin cuerpo; solo envía si hay un login en curso (código pendiente) · 429 antes de 60 s desde el envío anterior (`Retry-After`) o al superar `MS01_REGISTRO_ENVIOS_MAXIMOS` en la ventana · 503 si ms08 falla. |
| `POST /auth/token/refrescar` | Cookie `ud_refresh` (el `Authorization` se ignora) | 200 como `/auth/mfa/verificar`, con un refresh token nuevo: el anterior queda revocado y encadenado (`reemplazado_por`). El access token trae los roles, el estado y el premium actuales · 401 sin cookie, vencida, revocada, cuenta inactiva, o **reuso** de un refresh ya rotado (revoca todas las sesiones del usuario); la respuesta borra la cookie. |
| `POST /auth/logout` | JWT; cookie opcional | 204 y borra la cookie. El `jti` queda en `jwt:deny:{jti}` hasta que el token venza. Detrás de inf01 el token puede pasar hasta 30 s más por la caché de `auth_request`. |
| `POST /auth/contrasena/recuperar` | `{ correo }` | 202 exista o no el correo; el código va al canal del MFA y se guarda en `recuperacion:{userId}` (aparte del MFA) · 429 antes de 60 s por correo o al superar los envíos de la ventana · 503 si ms08 falla. |
| `POST /auth/contrasena/restablecer` | `{ correo, codigo, contrasenaNueva }` (misma regla de contraseña del registro) | 204: cambia la contraseña, revoca todas las sesiones y levanta el bloqueo del login · 400 contraseña inválida · 401 código incorrecto (`intentosRestantes`) o vencido · 429 intentos agotados. |
| `GET /auth/verificar` | Cabecera `Authorization: Bearer …` | 204 con `X-Usuario-Id`, `X-Usuario-Roles` (separados por coma), `X-Usuario-Estado`, `X-Usuario-Premium` (`true`/`false`) · 401 si falta, está vencido, alterado, es de otro emisor o fue revocado (logout o versión de sesión vieja). |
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

**Access token (JWT RS256):** `iss` = `MS01_JWT_EMISOR`, `sub` = id del usuario, `jti`, `iat`, `exp`, `roles` (lista), `estado`, `nombre` (nombre y apellido, para mostrar), `premium` (booleano, proyección de ms11), `sv` (versión de sesión). La cabecera lleva `kid` = huella de la llave. Un token cuyo `sv` es menor que `jwt:deny:usuario:{sub}` está revocado: pasa al cambiar la contraseña, los roles, el estado o el premium, y al detectar reuso de un refresh token. El cambio se ve en el siguiente refresco (HU-09 CA1).

**Perfil y preferencias** (JWT; el usuario sale del `sub`, nunca de la URL):

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `GET /usuarios/me` | — | 200 `{ id, correo, nombre, apellido, telefono, roles, estado, creadoEn, premium, perfil?: { nivelExperiencia, premiumHasta?, cuentaBrokerEstado?, interesesMercado, interesesSector } }`. `perfil` solo en inversionistas. Nunca el hash ni los datos del bróker. |
| `PATCH /usuarios/me` | `{ nivelExperiencia }` | 200 como el GET · 400 · 409 si es un usuario interno (sin perfil). |
| `PUT /usuarios/me/contrasena` | `{ contrasenaActual, contrasenaNueva }` | 204, borra la cookie y revoca todas las sesiones (incluida la actual) · 400 con `errores.contrasenaActual` si no coincide o `errores.contrasenaNueva` si es inválida o igual a la actual. |
| `GET, PUT /usuarios/me/intereses` | `{ interesesMercado: 0–10 códigos ^[A-Z][A-Z0-9]{1,9}$, interesesSector: 1–20 códigos ^[A-Z][A-Z0-9_]{1,29}$ }` | 200 con los intereses ordenados · 400 · 409 usuario interno. |
| `GET, PUT /usuarios/me/preferencias/notificaciones` | `{ notificaciones: [{ evento, canales: [EMAIL\|SMS\|WHATSAPP\|TELEGRAM] (0–4) }] }` (máx. 8; un evento repetido es 400 en `notificaciones[i].evento`) | 200 `{ personalizadas, notificaciones }` con **todos** los eventos (`canales: []` = no se notifica). Mientras `personalizadas=false` rigen las predeterminadas: todos los eventos por EMAIL. Eventos: `ORDEN_EJECUTADA`, `ORDEN_RECHAZADA`, `ORDEN_CANCELADA`, `MERCADO_APERTURA`, `MERCADO_CIERRE`, `SALDO_ACTUALIZADO`, `RESUMEN_DIARIO`, `ALERTA_PRECIO`. |
| `GET, PUT /usuarios/me/preferencias/visualizacion` | `{ tipoVista: GRAFICO\|LISTA, orden: PESO\|NOMBRE\|RENDIMIENTO\|VALOR, ocultarMenorPeso, umbralPesoPct? (0.1–50, 2 decimales) }` | 200 · 400 (el umbral es obligatorio si `ocultarMenorPeso` y debe faltar si no). Predeterminadas: GRAFICO, PESO, sin ocultar. |
| `GET, PUT /usuarios/me/preferencias/operaciones` | `{ tipoOrdenDefecto: MERCADO\|LIMITE\|STOP\|STOP_LIMITE, limiteDiarioUsd? (1–1000000, 2 decimales), dobleAutorizacion, umbralDobleAutUsd? (mismo rango) }` | 200 · 400 (el umbral es obligatorio si hay doble autorización, debe faltar si no y no puede superar el límite). Predeterminadas: MERCADO, sin límite, sin doble autorización. |
| `GET /interno/usuarios/{id}/preferencias/operaciones` | — (red backend, para ms04) | 200 como el GET anterior · 404. |

**Administración** (JWT con rol ADMINISTRADOR; otro rol recibe 403):

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `GET /admin/usuarios?rol=&estado=&texto=&pagina=0&tamano=20` | — (`tamano` 1–100, `texto` busca en correo y nombre) | 200 `{ contenido: [usuario], pagina, tamano, total }`, del más reciente al más antiguo · 400 filtro inválido. |
| `GET /admin/usuarios/{id}` | — | 200 `{ id, correo, nombre, apellido, telefono, roles, estado, creadoEn, estadoCambiadoEn, certificacion?, mfaExento }` · 400 id inválido · 404. |
| `POST /admin/usuarios` | `{ nombre, apellido, correo, telefono (E.164), roles: [COMISIONISTA\|ADMINISTRADOR\|OFICIAL_CUMPLIMIENTO\|JUNTA_DIRECTIVA], certificacion?: { numero, entidad, vigenteHasta (futura) } }` | 201 ACTIVO, sin contraseña conocida: la define con `POST /auth/contrasena/recuperar` · 400 (certificación obligatoria para COMISIONISTA) · 409 correo repetido. |
| `PATCH /admin/usuarios/{id}/roles` | `{ roles, certificacion? }` (conjunto completo) | 200 y revoca los access tokens del usuario · 400 si queda sin roles, si asigna INVERSIONISTA a quien no se registró como inversionista (19-nov: ya se puede quitar) o falta la certificación · 409 si se quita el rol al último administrador habilitado o a uno mismo, o la cuenta está sin verificar. |
| `PATCH /admin/usuarios/{id}/estado` | `{ estado: ACTIVO\|INACTIVO\|OPERACIONES_RESTRINGIDAS, motivo (5–300) }` | 200 y publica `UsuarioEstadoCambiado` con `actorId`; revoca los access tokens (INACTIVO además los refresh) · 409 si se desactiva al último administrador habilitado o a uno mismo, o la cuenta está sin verificar. |
| `PATCH /admin/usuarios/{id}/mfa` | `{ exigido: boolean }` | 200 con el usuario y su `mfaExento`. `exigido=false` (usuario de prueba): el login entrega la sesión sin código, `POST /interno/usuarios/{id}/otp` responde 202 `{ canal: "exento", destino: "" }` sin enviar nada y `…/otp/verificar` acepta cualquier código; si la cuenta llenó el registro y no confirmó el código, se activa y publica `UsuarioRegistrado`. `exigido=true`: vuelve a pedir el código y cierra todas las sesiones (refresh y access). Queda en el log `auditoria` (`apagar-mfa`, `exigir-mfa`, `login-sin-mfa`, `otp-omitido`) · 400 sin `exigido` · 404 · 409 si es el propio administrador. |

El primer administrador se crea al arrancar si no hay ninguno y `MS01_ADMIN_INICIAL_CORREO` (con `MS01_ADMIN_INICIAL_TELEFONO`) tiene valor.

**Evento `UsuarioRegistrado`** (contrato E01 de `ProyectoFinal/docs/arquitectura/contratos-eventos.md`): se escribe en el outbox **al verificar el teléfono**, no al registrarse, y un publicador lo envía a `/critico` → `acciones.eventos` con clave `UsuarioRegistrado` y publisher confirms. Cuerpo: `{ eventId, tipo, version: 1, productor: "ms01", ocurridoEn, usuarioId, correo, nombre, apellido, telefono, roles }`. Propiedades AMQP: `message_id` = `eventId`, `type`, `content_type: application/json`, persistente, `app_id: ms01`. Nunca incluye la contraseña ni los datos del bróker. Entrega al menos una vez: si inf02 no confirma, el lote se reenvía con el mismo `eventId`.

**Código de operación (OTP)** (S4-02c · HU-10 CA4 · HU-33; red backend, sin JWT). Reutiliza el MFA: 6 dígitos, HMAC con la pimienta y TTL de `MS01_MFA_VIGENCIA` (5 min) en db05, `MS01_MFA_INTENTOS_MAXIMOS` (3) por código, `MS01_REENVIO_ESPERA` (60 s) entre envíos y `MS01_REGISTRO_ENVIOS_MAXIMOS` por ventana, enviado por ms08 al canal del MFA. Llaves `otp:{deposito|retiro}:{userId}`, `…:intentos:{userId}`, `…:envios:{userId}` y `otp:{operacion}:espera:{userId}`, aparte de las del login: un código de operación nunca sirve para el login ni para otra operación. El código no aparece en logs ni en respuestas; la auditoría solo anota `otp-emitido`, `otp-usado` y `otp-agotado` con usuario y operación.

| Ruta | Cuerpo | Respuesta |
|---|---|---|
| `POST /interno/usuarios/{id}/otp` | `{ operacion: DEPOSITO\|RETIRO, referencia }`. La referencia la arma quien pide el código (ms06: `USD:150.00`, siempre con 2 decimales), `^[A-Za-z0-9:._-]{1,100}$`. | 202 `{ canal, destino (enmascarado), expiraEn: 300 }`; reemplaza el código anterior de la misma operación · 400 · 403 si la cuenta no está ACTIVO (restringida o inactiva) · 404 · 429 antes de 60 s (`Retry-After`) o al superar los envíos de la ventana · 503 si ms08 falla (el código se borra). |
| `POST /interno/usuarios/{id}/otp/verificar` | `{ operacion, referencia, codigo (6 dígitos) }`, con la misma operación y referencia de la solicitud. | 204: correcto y **consumido** (dos verificaciones simultáneas: solo una pasa) · 401 con `intentosRestantes` si el código no coincide (otra referencia también cuenta como incorrecto) · 401 sin `intentosRestantes` si venció, ya se usó o nunca se pidió · 403 cuenta no ACTIVO · 404 · 429 al agotar los intentos (el código se invalida; hay que pedir otro). |

Pendientes del contrato: corrección de datos del bróker con `DatosIdentificacionActualizados` (HU-08 CA3) y cambio de correo o teléfono con verificación (HU-13 CA3); ambos necesitan un evento nuevo y el lado de ms05.

### Avatar y foto de perfil (AUD-232, 15-nov)

Protocolo completo: `ProyectoFinal/docs/apuntes/2026-11-14-foto-perfil-avatar.md`.

- `GET/PATCH /usuarios/me` agregan `avatar: { tipo: "PREDETERMINADO" | "FOTO", color: "#RRGGBB", url: "/api/usuarios/{id}/avatar?v=p1" | "…?v=f{n}" }`. La `v` cambia cuando cambia la imagen.
- `color` = `PALETA_V1[primerByte(SHA-256(uuid en minúsculas)) mod 16]` (16 colores con contraste ≥ 4,9:1 con blanco); lo calculan igual la migración V10 (backfill), Java (`PaletaAvatar`) y el frontend (`core/avatar.ts`).
- Al crear un usuario (registro, `POST /admin/usuarios` o administrador inicial) se guarda su fila en `usuario_avatar` en la misma transacción (evento de dominio `UsuarioCreado`) y, tras el commit, en otro hilo, se sube el SVG a db21. Si db21 falla el registro no falla: un reconciliador (`MS01_AVATARES_RECONCILIAR_CADA`, 5 min) sube los pendientes.
- Nunca se guarda la imagen original: solo el PNG circular de 256 × 256. Como mucho dos fotos se procesan a la vez para no competir con `/auth/verificar`.
- Claves: db05 `avatar:subidas:{id}` (ventana de 1 h).
- Secretos en Infisical `/ms01`: `AZURE_BLOB_CUENTA`, `AZURE_BLOB_AVATARES_CONTENEDOR`, `AZURE_BLOB_AVATARES_SAS`.
- Pendiente: `avatar` en `/admin/usuarios`, borrar los blobs al anonimizar (habeas data) y barrido de huérfanos.

## Llamadas síncronas a otros servicios

| Destino | Interfaz | Motivo |
|---|---|---|
| ms08 | `POST /interno/envios/mfa` | Envío inmediato del código MFA, de verificación del registro, de recuperación de contraseña y de operación; no pasa por el bus. |
| ms12 | `GET /interno/asociaciones/vigente?comisionistaId=&clienteId=` | **AUD-232.** Si el comisionista puede ver la foto del cliente. Respuesta guardada 60 s en memoria; timeout 500 ms (`MS12_TIMEOUT`); si falla o ms12 no lo tiene, la respuesta es no (falla cerrado → 404). |
| db21 (Azure Blob) | REST `PUT/GET/DELETE https://accionesudpatrones.blob.core.windows.net/avatares/…` con SAS (`x-ms-version: 2023-11-03`) | **AUD-232.** `usuarios/{id}/predeterminado-v1.svg` y `usuarios/{id}/foto-v{n}.png`; Put Blob con `If-None-Match: *` (inmutables). |

Expuestas a otros servicios (red backend):

| Consumidor | Interfaz | Motivo |
|---|---|---|
| ms05 | `GET /interno/usuarios/{id}/datos-broker` | Datos personales para abrir la cuenta en Alpaca; no viajan en `UsuarioRegistrado` porque el evento se copia a `/soporte`. |
| ms08 | `GET /interno/usuarios/{id}/contacto` | Correo y teléfono para avisar por el canal preferido (S5-02) a quien no llegó por `UsuarioRegistrado`. |
| ms04 | `GET /interno/usuarios/{id}/preferencias/operaciones` | Tipo de orden por defecto, límite diario y doble autorización (HU-32). |
| ms06 | `POST /interno/usuarios/{id}/otp` y `…/otp/verificar` | Código de un solo uso de depósitos y retiros (HU-33). |

## Eventos publicados (RabbitMQ, con outbox)

| Evento | Canal | Consumidores |
|---|---|---|
| `UsuarioRegistrado` | `/critico` → `/soporte` | ms05, ms08, ms09, ms10 |
| `PreferenciasActualizadas` | `/soporte` (directo) | ms08, ms09, ms10 |
| `UsuarioEstadoCambiado` | `/critico` → `/soporte` | ms04, ms08, ms09, ms13 |
| `DatosBrokerActualizados` (E34, 12-nov) | `/critico` → `/soporte` | ms05 (reintenta la cuenta en Alpaca), ms09 |

`PreferenciasActualizadas` (E02) lleva la foto completa: `{ usuarioId, notificaciones: [{ evento, canales }] con los 8 eventos, interesesMercado, interesesSector, nivelExperiencia }` (`PRINCIPIANTE` \| `INTERMEDIO` \| `AVANZADO`, `null` sin perfil; 18-nov, para los tipos de usuario del dashboard de la junta en ms10); sale al guardar notificaciones, intereses o el nivel. Mientras un usuario nunca lo haya publicado, ms08 debe aplicar las predeterminadas (todo por EMAIL). `UsuarioEstadoCambiado` (E03): `{ usuarioId, estadoAnterior, estadoNuevo, motivo, actorId }`, con `actorId: null` cuando el cambio viene de un evento de ms09. `DatosBrokerActualizados` (E34): `{ usuarioId }`, sin datos personales; ms05 los vuelve a pedir a `/interno/usuarios/{id}/datos-broker`.

## Eventos consumidos

Cola `ms01.eventos` de `/critico` (la declara inf05). Cada `eventId` se registra en `inbox` en la misma transacción que su efecto (una entrega repetida no hace nada) y se descartan los eventos con `ocurridoEn` anterior al último cambio aplicado. Un mensaje que no cumple el contrato va directo a `ms01.eventos.dlq`; un error de infraestructura se reintenta dos veces antes.

| Evento | Publicador | Efecto en ms01 |
|---|---|---|
| `UsuarioRestringido` | ms09 | ACTIVO → OPERACIONES_RESTRINGIDAS (exige `motivo`), publica E03 sin actor y revoca los access tokens. |
| `RestriccionLevantada` | ms09 | OPERACIONES_RESTRINGIDAS → ACTIVO y publica E03. |
| `SuscripcionActivada` | ms11 | `perfil.premium_hasta = periodoFin`; revoca los access tokens para que el siguiente lleve `premium: true`. |
| `SuscripcionCancelada` | ms11 | `premium_hasta = periodoFin` si `cancelarAlFinal`, si no `ocurridoEn`; revoca los access tokens. |
| `CuentaBrokerCreada` | ms05 | Guarda `cuentaExternaId` y `estado` (`^[A-Z_]{2,30}$`) en el perfil. Con `estado: REJECTED` (12-nov) `cuentaExternaId` puede ser `null` y se guardan `motivo` (hasta 500), `campos` (`^[a-zA-Z.]{2,40}$`, tabla `perfil_cuenta_broker_campo`) e `interno`; cualquier otro estado los limpia. |
