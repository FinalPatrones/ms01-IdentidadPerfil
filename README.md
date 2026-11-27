# ms01 — Identidad y Perfil

Microservicio de **Acciones UD**, plataforma web de day trading del proyecto final de *Diseño Arquitectural de Software y Patrones* (Universidad Distrital).

| Campo | Valor |
|---|---|
| ID | ms01 |
| Dominio | Cuenta |
| Lenguaje / framework | Java · Spring Boot |
| Almacenamiento | db01 PostgreSQL (`bd_identidad`) · db05 redis-state |
| Contratos | [contratos.md](contratos.md) (borrador) |
| Estado | Completo para el Inc. 1 y EP-03: registro con verificación, login con MFA, sesión (JWT RS256 + refresh rotativo), recuperación de contraseña, perfil, preferencias, administración de usuarios internos y eventos (outbox e inbox). Pendientes en [docs/backlog.md](docs/backlog.md). |

## Qué hace

Es el **único dueño del agregado usuario**: credenciales, segundo factor (MFA), tokens, roles, estado y perfil. Fusiona en un solo servicio lo que en versiones anteriores eran Auth y Usuarios.

- Registro con datos personales, intereses (mercados y sectores) y nivel (principiante o experimentado).
- Inicio de sesión con contraseña + código de verificación (MFA) por correo, SMS o WhatsApp; bloqueo temporal tras 5 contraseñas fallidas o 3 códigos fallidos; reenvío del código cada 60 s.
- Access token JWT (RS256, 15 min) y refresh token opaco en cookie HttpOnly, de un solo uso (rotación con detección de reuso); logout y revocación de todas las sesiones al cambiar contraseña, rol o estado.
- Recuperación de contraseña con código de un solo uso; los usuarios internos la usan para definir la primera.
- Verificación de tokens para el gateway (inf01) y publicación de las llaves públicas (JWKS).
- Roles: inversionista, comisionista, administrador, legal/cumplimiento y junta directiva.
- Estado del usuario: activo, **Operaciones Restringidas** (por ms09 o un administrador) o inactivo; administración de usuarios internos con la certificación del comisionista.
- Preferencias de notificación, de visualización del portafolio y de operaciones (tipo de orden por defecto, límite diario, doble autorización).
- Marca de usuario premium en el token cuando ms11 activa la suscripción.

## Para qué lo hace

Todos los demás servicios necesitan saber **quién** hace la petición y **qué puede hacer**. Concentrar identidad y perfil en un solo agregado permite que el registro sea una única transacción local (sin coordinar dos servicios) y que la superficie de ataque más sensible del sistema viva en un solo lugar, con los controles de seguridad más estrictos. Los demás servicios reciben los cambios del usuario por eventos y guardan su propia copia, así no dependen de ms01 en cada operación.

## Cómo lo hace

**Stack**

- Spring Boot 4.1 con **Spring Security** como resource server (autorización por rol, bcrypt costo 12).
- JWT RS256 firmado con Nimbus y JWKS público: cualquier servicio, en cualquier lenguaje, puede validar el token sin consultar a ms01. No se usa Spring Authorization Server (no hace falta OAuth2 completo).
- Spring Data JPA sobre PostgreSQL con Flyway y Spring Data Redis para MFA, límites y lista de revocación.
- Spring AMQP para publicar en `/critico` y `/soporte` (inf02) y consumir `ms01.eventos`.

**Flujo de login con MFA**

1. `POST /auth/login` valida credenciales y genera un código MFA.
2. El código se guarda **como hash con TTL** en db05 (`mfa:{userId}`) y se cuentan los intentos (`mfa:intentos:{userId}`).
3. ms01 pide el envío a ms08 por el endpoint interno síncrono `POST /interno/envios/mfa`. **El código nunca pasa por RabbitMQ**: no queda en colas, DLQ ni auditoría.
4. `POST /auth/mfa/verificar` compara el hash y entrega el access token en el cuerpo y el refresh token en la cookie `ud_refresh` (HttpOnly, Secure, SameSite=Strict, Path `/api/auth`).

**Revocación:** el logout guarda el `jti` en db05 (`jwt:deny:{jti}`) con la vida restante del token. Para revocar todos los tokens de un usuario sube `usuario.version_sesion` (claim `sv`) y la publica en `jwt:deny:usuario:{id}`; los tokens con una versión menor se rechazan. Ambas listas se consultan en cada validación, incluida la subpetición `auth_request` de inf01.

**Publicación de eventos:** patrón **outbox transaccional**. El evento se guarda en la tabla outbox de `bd_identidad` en la misma transacción que el cambio; un proceso aparte lo publica en inf02. Si RabbitMQ no está disponible, el evento espera en la base.

**Datos**

| Almacén | Contenido |
|---|---|
| db01 · `bd_identidad` | usuarios, credenciales (hash), roles, datos del bróker (documento cifrado con AES-GCM), perfil, intereses, preferencias, refresh tokens (hash), certificaciones, outbox, inbox |
| db05 | `mfa:*`, `recuperacion:*`, `login:fallos:*`, `login:bloqueo:*`, `*:espera:*`, `jwt:deny:{jti}`, `jwt:deny:usuario:{id}` |

**Eventos**

- Publica (outbox): `UsuarioRegistrado` y `UsuarioEstadoCambiado` en `/critico`; `PreferenciasActualizadas` en `/soporte`.
- Consume de `ms01.eventos` (`/critico`, con inbox): `UsuarioRestringido` y `RestriccionLevantada` (ms09), `SuscripcionActivada` y `SuscripcionCancelada` (ms11), `CuentaBrokerCreada` (ms05). Un mensaje fuera de contrato va directo a `ms01.eventos.dlq`.

**Principios de diseño**

| Principio | Qué facilita |
|---|---|
| Alta cohesión | Identidad y perfil son el mismo agregado: el registro es una sola transacción. |
| Mínimo privilegio | Cada rol recibe en el token solo los permisos que necesita. |
| Defensa en profundidad | Contraseña, MFA, revocación y límite de peticiones en el gateway. |
| Diseño sin estado | Con JWT no hay sesión compartida; se pueden levantar réplicas. |
| Minimización de datos sensibles | El código MFA no viaja por el bus, se guarda como hash y expira. |
| Comunicación por eventos | Los demás servicios guardan su copia de las preferencias. |

## Pendientes

Ver [docs/backlog.md](docs/backlog.md). La validación del JWT en inf01 (PV-06) quedó resuelta con `auth_request` contra `GET /auth/verificar`.

## S6-36 · Edición de identificación y sincronización con Alpaca

CU-34 / RF-57; **HU-08 CA3 en el backlog y HU-05 CA3 en la especificación**. El PATCH `/usuarios/me`
acepta identificación y dirección parciales. Guarda los valores locales, historial (documento cifrado),
una versión incremental por usuario, el estado PENDIENTE y `DatosIdentificacionActualizados` en el outbox,
todo en una transacción. El evento solo lleva nombres de campos, sin valores personales. La lista candidata
de campos está centralizada en `IdentificacionServicio.CAMPOS_MODIFICABLES`; debe recortarse cuando se acuerde
qué admite Alpaca para cuentas activas. No se añaden librerías ni se cambian los eventos anteriores.

GET `/usuarios/me` incluye `sincronizacionBroker { versionDatos, estado, motivo?, fecha }` desde el primer envío.
Un dato guardado no se considera aplicado por el bróker hasta SINCRONIZADO. Una edición pendiente impide otra
con diferencias (409); un rechazo permite corregir y enviar otra versión con origen CORRECCION_RECHAZO.
Las respuestas provisionales `CuentaBrokerActualizada` y `ActualizacionBrokerRechazada` pasan por el inbox y
solo resuelven la versión pendiente coincidente. El estado de apertura de la cuenta sigue siendo independiente.

ms05 obtiene los valores exactos por `GET /interno/usuarios/{id}/identificacion/versiones/{versionDatos}`,
solo en red backend; el endpoint anterior de datos del bróker no ofrece instantáneas por versión.
Ni valores ni motivos deben registrarse en logs (RNF-10).

**Infraestructura pendiente verificada en inf05:** existe `ms05.eventos` en `/critico`, pero falta su binding
`DatosIdentificacionActualizados`; también faltan los bindings de ambas respuestas hacia `ms01.eventos`.
El binding del evento anterior `DatosBrokerActualizados` tampoco aparece en esa lista. Esta tarea no modifica
inf05, ms05 ni frontend. Contratos completos, ejemplos y bindings requeridos en [contratos.md](contratos.md#s6-36--sincronización-de-identificación-con-el-bróker).

Migración nueva: [V11__sincronizacion_identificacion_broker.sql](src/main/resources/db/migration/V11__sincronizacion_identificacion_broker.sql).
Validación en Windows: `mvnw.cmd test` y `mvnw.cmd verify` (pruebas, compilación estricta, Checkstyle, PMD y JaCoCo).

## Ejecución local

Spring Boot 4.1.1, Maven, Java 17. Necesita PostgreSQL (db01, base `bd_identidad`), Redis (db05) y ms08 para enviar el código MFA. Flyway crea el esquema al arrancar (`src/main/resources/db/migration`).

```bash
# Infraestructura temporal para desarrollo
docker run -d --rm --name db01-local -e POSTGRES_USER=ms01 -e POSTGRES_PASSWORD=ms01local \
  -e POSTGRES_DB=bd_identidad -p 127.0.0.1:5401:5432 postgres:17
docker run -d --rm --name db05-local -p 127.0.0.1:6390:6379 redis:7-alpine redis-server --requirepass redislocal

# ms08 en modo simulado (desde su repo): NOTIFICACIONES_MODO=simulado ENVIOS_PRUEBA_HABILITADOS=true PORT=3108 node dist/main.js

JDBC_DATABASE_URL=jdbc:postgresql://localhost:5401/bd_identidad POSTGRES_USER=ms01 POSTGRES_PASSWORD=ms01local \
REDIS_STATE_URL=redis://:redislocal@localhost:6390/0 MS08_URL=http://localhost:3108 \
SECRET_APP=secreto-local MS01_ADMIN_INICIAL_CORREO=admin@ejemplo.com MS01_ADMIN_INICIAL_TELEFONO=+573001110000 \
MS01_EVENTOS_CONSUMIR=false ./mvnw spring-boot:run   # http://localhost:8080
```

### Variables de entorno

En la VPS, las de conexión llegan en `ms01.datos.env` (rol `bases_datos` de inf05); las propias llegan en `ms01.env`, que escribe el rol `secretos_servicios` de inf05 desde Infisical (`/compartidos` y `/ms01`).

| Variable | Por defecto | Uso |
|---|---|---|
| `JDBC_DATABASE_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `localhost:5432/bd_identidad`, `ms01`, vacío | db01. |
| `REDIS_STATE_URL` | `redis://localhost:6379/0` | db05: códigos, límites y lista de revocación. |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | `localhost`, `5672`, `ms01`, vacío | inf02; ms01 se conecta a `/critico` y a `/soporte` con el mismo usuario. |
| `MS01_EVENTOS_CONSUMIR` | `true` | `false` apaga el consumo de `ms01.eventos` (local sin inf02). |
| `SECRET_APP` (o `MS01_DOCUMENTO_SECRETO`) | — | **Obligatorio.** De él se derivan las llaves del cifrado del número de documento; cambiarlo deja ilegibles los documentos guardados. |
| `TELEGRAM_ACTIVO`, `TELEGRAM_BOT_USUARIO` | `false`, vacío | Interruptor del canal y usuario del bot (Infisical `/compartidos`). |
| `MS01_TELEGRAM_VIGENCIA_ENLACE` | `10m` | Vigencia del enlace de vinculación. |
| `MS08_URL`, `MS08_TIMEOUT` | `http://ms08:3000`, `5s` | Envío síncrono del código MFA. |
| `MS01_JWT_LLAVE_PRIVADA` | vacío | PEM PKCS#8 RSA. Vacío: llave temporal (los tokens mueren al reiniciar). |
| `MS01_JWT_EMISOR`, `MS01_JWT_DURACION` | `acciones-ud-ms01`, `15m` | Claim `iss` y vigencia del access token. |
| `MS01_MFA_PIMIENTA` | `SECRET_APP` | Secreto del HMAC del código. Por defecto es `SECRET_APP`, el secreto común (Infisical `/compartidos`); si ninguno está, aleatoria por arranque. |
| `MS01_MFA_VIGENCIA`, `MS01_MFA_INTENTOS_MAXIMOS` | `5m`, `3` | Vigencia del código e intentos antes de invalidarlo (HU-10 CA2); al agotarlos se bloquea el login. |
| `MS01_REFRESH_DURACION` | `7d` | Vigencia del refresh token. |
| `MS01_COOKIE_RUTA`, `MS01_COOKIE_SEGURA` | `/api/auth`, `true` | Ruta y `Secure` de la cookie del refresh token. |
| `MS01_LOGIN_INTENTOS_MAXIMOS`, `MS01_LOGIN_INTENTOS_IP`, `MS01_LOGIN_VENTANA`, `MS01_LOGIN_BLOQUEO` | `5`, `20`, `15m`, `15m` | Contraseñas fallidas por correo y por IP en la ventana, y duración del bloqueo. |
| `MS01_REENVIO_ESPERA` | `60s` | Espera mínima entre dos envíos de código (HU-10 CA3). |
| `MS01_ADMIN_INICIAL_CORREO`, `MS01_ADMIN_INICIAL_TELEFONO` | vacío | Primer administrador: se crea al arrancar si no hay ninguno; define su contraseña con la recuperación. |
| `MS01_MFA_CANAL` | `correo` | Canal de ms08 para el código: `correo` (a la dirección del usuario), `sms` o `whatsapp` (a su teléfono). `correo` mientras Twilio esté en Trial: SMS no envía texto propio y el sandbox de WhatsApp exige que el usuario escriba antes. |
| `AZURE_BLOB_CUENTA`, `AZURE_BLOB_AVATARES_CONTENEDOR`, `AZURE_BLOB_AVATARES_SAS` | vacío, `avatares`, vacío | db21: avatares y fotos de perfil (AUD-232), Infisical `/ms01`. La SAS está ligada a la política `ms01-avatares` y solo vale desde la IP de producción. Vacía: las fotos responden 503 y los SVG quedan pendientes. |
| `MS01_AVATARES_SUBIDAS_POR_HORA`, `MS01_AVATARES_RECONCILIAR_CADA` | `10`, `5m` | Cambios de foto por hora y cada cuánto se suben los SVG pendientes a db21. |
| `MS12_URL`, `MS12_TIMEOUT` | `http://ms12:8000`, `500ms` | Si el comisionista puede ver la foto de un cliente; sin respuesta, no (falla cerrado). |

### Calidad

```bash
make calidad    # = ./mvnw verify: javac -Werror, pruebas, Checkstyle, PMD y cobertura JaCoCo >= 80 %
make lint       # solo compilación, Checkstyle y PMD
```

Lo mismo corre en `.github/workflows/calidad.yml` en cada PR hacia `main` (servidores de GitHub).

Reglas en `config/checkstyle.xml` y `config/pmd.xml`; reporte de cobertura en `target/site/jacoco/index.html`.

### Pruebas de integración (Postman)

`postman/ms01-identidad.postman_collection.json` (148 peticiones) recorre registro → verificación → login con MFA (código leído del buzón de ms08 simulado) → bloqueo y recuperación de contraseña → refresco, reuso y logout → perfil y preferencias → código de operación de ms06 (OTP de depósito y retiro) → avatar y foto de perfil → administración de usuarios internos, con los casos de error (400, 401, 403, 404, 409, 429).

Requisitos del ms01 bajo prueba: `MS01_ADMIN_INICIAL_CORREO=admin@ejemplo.com` (el `adminCorreo` del entorno), un `MS01_ADMIN_INICIAL_TELEFONO` válido y `TELEGRAM_ACTIVO=true`, `TELEGRAM_BOT_USUARIO=AccionesUDbot` y `MS01_REENVIO_ESPERA=3s` para no esperar 60 s entre envíos. Se puede correr varias veces sobre la misma base.

```bash
make integracion MS01_URL=http://localhost:8080 MS08_URL=http://localhost:3108
```

## Referencias

- Catálogo de arquitectura, sección 2.1 (repositorio de documentación del proyecto).
- [contratos.md](contratos.md)

## Licencia

Software propietario. © 2026 Daniel Mateo Ballesteros Molina, Carlos Alberto Barriga Gamez, Laura Culma y Alejandro Nuñez. Todos los derechos reservados.

No se permite usar, copiar, modificar, distribuir ni desplegar este código sin autorización escrita de los titulares. El docente y los evaluadores de la Universidad Distrital pueden consultarlo y ejecutarlo para revisarlo y calificarlo. Las dependencias de terceros conservan sus propias licencias. Las condiciones completas están en [`LICENSE`](LICENSE).
