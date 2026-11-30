# Manual técnico — ms01: Identidad y Perfil

## 1. Descripción general

ms01 es el microservicio del dominio Cuenta de **Acciones UD** y propietario del agregado usuario. Centraliza credenciales, autenticación, sesiones, roles, estado, identificación y perfil. Expone una API HTTP y comunica cambios de identidad mediante eventos.

Sus responsabilidades son:

- Registrar inversionistas con identificación, dirección, declaraciones, origen de fondos y aceptación de acuerdos; verificar su contacto antes de activar la cuenta.
- Autenticar con contraseña y MFA; emitir y validar JWT, renovar sesiones y recuperar contraseñas.
- Administrar usuarios internos, certificaciones de comisionistas, roles, estado y exención de MFA.
- Gestionar intereses, nivel bursátil, preferencias de notificación, operación y visualización.
- Vincular Telegram, administrar avatares y proporcionar códigos OTP para operaciones sensibles.
- Mantener proyecciones de suscripción premium, restricciones y cuenta del bróker; versionar cambios de identificación y su sincronización.

La apertura y actualización de cuentas externas se coordina con ms05. ms01 conserva los datos de identidad y su estado local; no ejecuta órdenes bursátiles ni mantiene saldos.

## 2. Tecnologías y arquitectura interna

### 2.1. Stack

| Tecnología | Uso |
|---|---|
| Java 17, Spring Boot 4.1.1 | Aplicación y configuración |
| Maven Wrapper | Compilación y empaquetado JAR |
| Spring MVC, Jakarta Validation | API REST y validación de DTO |
| Spring Security, OAuth2 Resource Server, Nimbus | Autorización, JWT RS256 y JWKS |
| Spring Data JPA, PostgreSQL, Flyway | Persistencia y migraciones de esquema |
| Spring Data Redis | MFA, OTP, límites y revocación de accesos |
| Spring AMQP, RabbitMQ | Publicación outbox y consumo inbox |
| Spring RestClient | Comunicación HTTP con servicios y almacenamiento |
| Azure Blob Storage | Avatares SVG y fotografías PNG en contenedor privado |
| Springdoc 3.1.1, Actuator | OpenAPI, Swagger UI y salud |
| Checkstyle, PMD, JaCoCo | Análisis estático y cobertura |

### 2.2. Organización

El paquete base es `co.edu.udistrital.accionesud.identidad`.

| Ruta | Contenido |
|---|---|
| [src/main/java](src/main/java) | Código de aplicación |
| `web`, `web/dto`, `web/validacion` | Controladores, contratos HTTP y validación |
| `servicio` | Casos de uso, reglas de negocio y transacciones |
| `dominio`, `repositorio` | Entidades, enumeraciones y repositorios JPA |
| `jwt`, `mfa`, `sesion`, `cifrado` | Tokens, códigos, sesiones y protección de documentos |
| `eventos` | Contratos, enrutamiento, publicador y consumidor |
| `avatar`, `config` | Procesamiento de imágenes, adaptadores y configuración transversal |
| [src/main/resources/application.properties](src/main/resources/application.properties) | Propiedades y variables de entorno |
| [src/main/resources/db/migration](src/main/resources/db/migration) | Migraciones SQL; la migración V4 de cifrado está implementada en Java |
| [src/test](src/test), [postman](postman) | Pruebas automatizadas y colección HTTP |
| [config](config), [.github/workflows](.github/workflows) | Reglas de calidad y automatización |
| [contratos.md](contratos.md), [README.md](README.md) | Referencias de contratos y operación |

Se utiliza arquitectura por capas, inyección de dependencias, repositorios y adaptadores mediante interfaces para MFA y avatares. Las operaciones de negocio usan transacciones locales. Los patrones **outbox transaccional** e **inbox idempotente** desacoplan persistencia y mensajería; el publicador procesa lotes con `FOR UPDATE SKIP LOCKED`, permitiendo concurrencia entre instancias.

```mermaid
flowchart LR
    C[Cliente] --> G[inf01: gateway]
    G --> W[API MVC y Spring Security]
    W --> S[Servicios de negocio]
    S --> P[(db01: PostgreSQL)]
    S --> R[(db05: Redis)]
    S --> N[ms08: notificaciones]
    S --> A[Azure Blob: avatares]
    S --> M[ms12: asociaciones]
    P --> O[Publicador outbox]
    O --> Q[inf02: RabbitMQ]
    Q --> I[Consumidor e inbox]
    I --> S
```

## 3. Configuración e instalación

### 3.1. Prerrequisitos y puertos

Se requiere JDK 17 y acceso a las dependencias de Maven para compilar. El Wrapper evita instalar Maven por separado. Para ejecutar se necesitan PostgreSQL con la base `bd_identidad`, Redis y un secreto persistente de cifrado. ms08 debe estar disponible para enviar códigos. RabbitMQ permite la integración por eventos; Azure Blob habilita el almacenamiento de imágenes y ms12 resuelve asociaciones para acceso de comisionistas a fotografías.

| Servicio | Puerto/configuración predeterminada |
|---|---|
| ms01 HTTP | `8080`; puede cambiarse con `SERVER_PORT` |
| PostgreSQL | `5432` |
| Redis | `6379`, base lógica `0` |
| RabbitMQ AMQP | `5672`; vhosts `/critico` y `/soporte` |
| ms08 | `http://ms08:3000` |
| ms12 | `http://ms12:8000` |

Flyway aplica las migraciones al arrancar. Hibernate usa `ddl-auto=validate` y `open-in-view=false`: el esquema lo administra Flyway, no Hibernate.

### 3.2. Variables de entorno

Los valores sensibles deben suministrarse por el entorno o por archivos de secretos excluidos del control de versiones. Los valores vacíos de contraseña son valores de configuración, no credenciales operativas.

| Variables | Valor predeterminado / función |
|---|---|
| `JDBC_DATABASE_URL` | `jdbc:postgresql://localhost:5432/bd_identidad` |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Usuario `ms01`; contraseña vacía |
| `REDIS_STATE_URL` | `redis://localhost:6379/0` |
| `SECRET_APP`, `MS01_DOCUMENTO_SECRETO` | Secreto persistente obligatorio para documentos; la variable específica tiene prioridad |
| `MS01_DOCUMENTO_LLAVE_TEMPORAL` | `false`; la llave temporal está reservada para pruebas |
| `MS01_JWT_LLAVE_PRIVADA` | PEM RSA PKCS#8; vacía genera una clave por arranque |
| `MS01_JWT_EMISOR`, `MS01_JWT_DURACION` | `acciones-ud-ms01`, `15m` |
| `MS01_MFA_PIMIENTA` | Usa `SECRET_APP` si no se define; sin ambos, pimienta temporal |
| `MS01_MFA_VIGENCIA`, `MS01_MFA_INTENTOS_MAXIMOS` | `5m`, `3` |
| `MS01_MFA_CANAL` | `correo`; también admite `sms` y `whatsapp` |
| `MS08_URL`, `MS08_TIMEOUT` | `http://ms08:3000`, `5s` |
| `MS01_REFRESH_DURACION` | `7d` |
| `MS01_COOKIE_RUTA`, `MS01_COOKIE_SEGURA` | `/api/auth`, `true`; en HTTP local usar `/auth`, `false` |
| `MS01_LOGIN_INTENTOS_MAXIMOS`, `MS01_LOGIN_INTENTOS_IP` | `5` por correo y `20` por IP |
| `MS01_LOGIN_VENTANA`, `MS01_LOGIN_BLOQUEO` | `15m`, `15m` |
| `MS01_REENVIO_ESPERA` | `60s` |
| `MS01_REGISTRO_ENVIOS_MAXIMOS`, `MS01_REGISTRO_VENTANA_ENVIOS` | `5`, `15m` |
| `MS01_VERSION_ACUERDO_CLIENTE`, `MS01_VERSION_HABEAS_DATOS` | Versiones registradas de aceptación; por defecto `alpaca-customer-agreement-2026-10` y `acciones-ud-habeas-datos-2026-11` |
| `MS01_ADMIN_INICIAL_CORREO`, `MS01_ADMIN_INICIAL_TELEFONO` | Habilitan la creación del primer administrador si no existe ninguno |
| `MS01_ADMIN_INICIAL_NOMBRE`, `MS01_ADMIN_INICIAL_APELLIDO` | `Administrador`, `Acciones UD` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT` | `localhost`, `5672` |
| `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | Usuario `ms01`; contraseña vacía |
| `MS01_EVENTOS_COLA`, `MS01_EVENTOS_CONSUMIR` | `ms01.eventos`, `true` |
| `MS01_OUTBOX_HABILITADO`, `MS01_OUTBOX_INTERVALO` | `true`, `1s` |
| `MS01_OUTBOX_LOTE`, `MS01_OUTBOX_ESPERA_CONFIRMACION` | `100`, `5s` |
| `TELEGRAM_ACTIVO`, `TELEGRAM_BOT_USUARIO` | `false`, vacío |
| `MS01_TELEGRAM_VIGENCIA_ENLACE` | `10m` |
| `AZURE_BLOB_CUENTA`, `AZURE_BLOB_AVATARES_CONTENEDOR` | Cuenta vacía; contenedor `avatares` |
| `AZURE_BLOB_AVATARES_SAS`, `AZURE_BLOB_ENDPOINT` | SAS y endpoint alternativo de almacenamiento |
| `MS01_AVATARES_TIMEOUT`, `MS01_AVATARES_SUBIDAS_POR_HORA` | `5s`, `10` |
| `MS01_AVATARES_RECONCILIAR_CADA` | `5m`; lote configurado de 50 |
| `MS12_URL`, `MS12_TIMEOUT` | `http://ms12:8000`, `500ms`; caché de asociaciones de `60s` |

### 3.3. Ejecución local

Desde la raíz de este repositorio, con las dependencias levantadas, configure el entorno. Ejemplo PowerShell; las variables de secretos referenciadas deben existir previamente en la sesión:

```powershell
$env:JDBC_DATABASE_URL = 'jdbc:postgresql://localhost:5432/bd_identidad'
$env:POSTGRES_USER = 'ms01'
$env:POSTGRES_PASSWORD = $env:MS01_LOCAL_DB_PASSWORD
$env:REDIS_STATE_URL = 'redis://localhost:6379/0'
$env:SECRET_APP = $env:MS01_LOCAL_APP_SECRET
$env:MS08_URL = 'http://localhost:3108'
$env:MS01_COOKIE_RUTA = '/auth'
$env:MS01_COOKIE_SEGURA = 'false'
.\mvnw.cmd spring-boot:run
```

Para una ejecución aislada sin RabbitMQ, establecer `MS01_EVENTOS_CONSUMIR=false` y `MS01_OUTBOX_HABILITADO=false`; los eventos de negocio se conservan en PostgreSQL para su publicación al habilitar el publicador.

```powershell
# Empaquetar y ejecutar el artefacto
.\mvnw.cmd -B package
java -jar target/ms01-identidad-perfil-0.0.1-SNAPSHOT.jar

# Consultar salud y contrato
curl.exe -f http://localhost:8080/actuator/health
curl.exe -f http://localhost:8080/docs/openapi.json
```

### 3.4. Docker

El [Dockerfile](Dockerfile) compila con Temurin 17 JDK y ejecuta con Temurin 17 JRE, usuario de sistema UID 1001 y `MaxRAMPercentage=75`. La construcción omite pruebas; la validación de calidad se ejecuta por separado.

```powershell
docker build -t acciones-ud/ms01:local .
docker run -d --name ms01 -p 127.0.0.1:8080:8080 --env-file <archivo-env-seguro> acciones-ud/ms01:local
docker logs --tail 100 ms01
```

En el archivo de entorno, los hosts de PostgreSQL, Redis y ms08 deben ser accesibles desde el contenedor; `localhost` dentro de él designa el propio contenedor. Para servicios en el host de Docker Desktop puede usarse `host.docker.internal`; entre contenedores, nombres DNS de una red compartida. Este repositorio aporta la imagen; el Compose de despliegue pertenece a inf04.

## 4. Funcionamiento y persistencia

### 4.1. Procesos principales y reglas

**Registro.** En una transacción se guardan usuario, identificación protegida, dirección, declaraciones, origen de fondos, perfil y acuerdos. La edad mínima configurada es 18 años; correo normalizado y documento son únicos. La cuenta nace `PENDIENTE_VERIFICACION`; al validar el contacto pasa a `ACTIVO` y se registra `UsuarioRegistrado` en outbox. Los niveles admitidos son `PRINCIPIANTE`, `INTERMEDIO` y `AVANZADO`.

**Autenticación y sesiones.** La contraseña válida produce un desafío MFA. El código de seis dígitos se conserva como HMAC con TTL en Redis y se envía sincrónicamente mediante ms08. Su validación entrega el access token y una cookie de refresh `ud_refresh`, HttpOnly, Secure según configuración y SameSite=Strict. Una exención administrativa de MFA permite entregar sesión sin desafío y omitir OTP de operaciones.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant M as ms01
    participant R as Redis
    participant N as ms08
    C->>M: POST /auth/login
    M->>M: Validar contraseña, estado y límites
    M->>R: Guardar HMAC del código y TTL
    M->>N: POST /interno/envios/mfa
    N-->>C: Entrega del código por el canal configurado
    C->>M: POST /auth/mfa/verificar
    M->>R: Validar y consumir código
    M-->>C: JWT y cookie de refresh
```

Los refresh tokens son opacos, se almacenan como SHA-256 en PostgreSQL y se rotan en cada uso. Detectar el reuso de un token rotado revoca las sesiones del usuario. Logout revoca el `jti`; cambios de contraseña, roles y estado invalidan sesiones mediante versión `sv` y revocación en Redis. El primer administrador define su contraseña mediante recuperación.

**Perfil y preferencias.** El perfil bursátil corresponde a inversionistas; las operaciones que lo requieren devuelven conflicto para usuarios internos sin perfil. Los intereses usan códigos de mercado y sector con validación de formato, sin claves foráneas entre servicios. Las notificaciones predeterminadas se envían por EMAIL; al reemplazar preferencias, los eventos omitidos quedan sin canales. Telegram exige vinculación previa. La visualización valida la coherencia del umbral de peso; la doble autorización requiere un umbral positivo que no supere el límite diario si este está definido.

**Identificación y bróker.** La corrección de datos de apertura usa `/usuarios/me/datos-broker` y publica `DatosBrokerActualizados`. La edición parcial de identificación mediante `PATCH /usuarios/me` guarda historial cifrado, incrementa `versionDatos`, marca `PENDIENTE` y publica `DatosIdentificacionActualizados`, sin valores personales en ese evento. Otra edición con diferencias durante una sincronización pendiente produce `409`. Una respuesta de ms05 resuelve únicamente la versión pendiente coincidente como `SINCRONIZADO` o `RECHAZADO`. La sincronización de datos y la apertura de cuenta tienen estados independientes.

**OTP de operación.** Los códigos para depósitos y retiros están ligados al usuario, operación y referencia, por ejemplo moneda e importe. Cambiar la referencia invalida la coincidencia. Un código correcto se consume una sola vez; solo usuarios `ACTIVO` pueden utilizar el flujo.

**Avatares.** Se generan avatares SVG y se admiten fotos multipart en el campo `archivo`: PNG real de 256 × 256, máximo 256 KiB y esquinas transparentes. El servidor aplica máscara circular y recodifica desde píxeles sin metadatos. Procesa hasta dos imágenes simultáneamente. Los límites HTTP multipart son 512 KB por archivo y 600 KB por solicitud; la regla de negocio de la foto es más estricta. Un reconciliador guarda SVG por cargar al almacenamiento.

### 4.2. Datos persistidos

| Almacén | Datos principales |
|---|---|
| PostgreSQL: identidad | `usuario`, `usuario_rol`, catálogos de roles y estados |
| PostgreSQL: información personal | `usuario_identificacion`, `usuario_direccion`, `usuario_declaraciones`, `usuario_origen_fondos`, `aceptacion_acuerdo` |
| PostgreSQL: perfil | `perfil`, intereses, preferencias, certificaciones, vinculación Telegram y avatar |
| PostgreSQL: sesiones e integración | `refresh_token`, `outbox`, `inbox`, `historial_identificacion` |
| Redis | Códigos y contadores temporales, recuperación, límites de acceso, enlaces temporales y revocaciones JWT |
| Azure Blob | Objetos de imagen en contenedor privado; sus metadatos se gestionan desde ms01 |

Los documentos se cifran con AES-256-GCM y se indexan mediante huella HMAC-SHA256 para garantizar unicidad sin conservar el documento en claro. Las instantáneas históricas también protegen el documento. Las claves derivan del secreto configurado; conservarlo es imprescindible para recuperar los datos.

## 5. Comunicación e integraciones

### 5.1. API HTTP

Las rutas siguientes son directas al servicio. OpenAPI declara `/api` como base pública a través de inf01. El esquema de cuerpos y respuestas se consulta en `/docs/openapi.json`, la UI en `/docs/` y el detalle escrito en [contratos.md](contratos.md).

| Método | Ruta | Uso / acceso |
|---|---|---|
| POST | `/auth/registro`, `/auth/registro/verificar`, `/auth/registro/reenviar` | Registro y verificación; público |
| POST | `/auth/login`, `/auth/mfa/verificar`, `/auth/mfa/reenviar` | Login y MFA; público |
| POST | `/auth/token/refrescar` | Renovación mediante cookie |
| POST | `/auth/contrasena/recuperar`, `/auth/contrasena/restablecer` | Recuperación; público |
| POST | `/auth/logout` | Cierre de sesión; JWT |
| GET | `/auth/verificar` | Validación para gateway; JWT |
| GET | `/.well-known/jwks.json` | Clave pública; público |
| GET, PATCH | `/usuarios/me` | Consulta y edición del usuario del `sub` del JWT |
| PUT | `/usuarios/me/contrasena` | Cambio de contraseña; JWT |
| GET, PUT | `/usuarios/me/datos-broker`, `/usuarios/me/intereses` | Datos de apertura e intereses; JWT |
| GET, PUT | `/usuarios/me/preferencias/{notificaciones\|visualizacion\|operaciones}` | Consulta y reemplazo; JWT |
| PUT, DELETE | `/usuarios/me/avatar` | Subir foto o restablecer avatar; JWT |
| GET | `/usuarios/{id}/avatar` | Imagen con autorización de acceso; JWT |
| GET, DELETE | `/usuarios/me/telegram` | Estado o desvinculación; JWT |
| POST | `/usuarios/me/telegram/enlace` | Generar enlace de vinculación; JWT |
| GET, POST | `/admin/usuarios` | Listar o crear usuarios internos; ADMINISTRADOR |
| GET | `/admin/usuarios/{id}` | Consulta administrativa |
| PATCH | `/admin/usuarios/{id}/{roles\|estado\|mfa}` | Administración de roles, estado y exención MFA |
| GET | `/interno/usuarios/{id}/datos-broker` | Datos personales requeridos por ms05 |
| GET | `/interno/usuarios/{id}/identificacion/versiones/{versionDatos}` | Instantánea exacta de identificación para sincronización |
| GET | `/interno/usuarios/{id}/preferencias/operaciones` | Preferencias consultadas por ms04 |
| GET | `/interno/usuarios/{id}/contacto`, `/interno/usuarios/contactos` | Contacto individual o selección por rol para notificaciones |
| GET | `/interno/comisionistas`, `/interno/comisionistas/{id}` | Consulta de comisionistas |
| GET | `/interno/usuarios/{id}/avatar`, `/interno/usuarios/{id}/telegram` | Imagen y destino Telegram para otros componentes |
| POST | `/interno/usuarios/{id}/otp`, `/interno/usuarios/{id}/otp/verificar` | Emisión y consumo de OTP para ms06 |
| POST | `/interno/telegram/vinculos` | Completar vinculación desde el bot de ms08 |
| GET | `/actuator/health` | Salud; público |

Las expresiones entre llaves con alternativas en la tabla representan rutas separadas, no parámetros arbitrarios.

### 5.2. Eventos

El publicador envía mensajes persistentes al exchange `acciones.eventos`, con routing key igual al tipo de evento y confirmaciones del bróker. El sobre JSON v1 incluye `eventId`, `tipo`, `version`, `productor` y `ocurridoEn`.

| Dirección | Evento | Canal y efecto |
|---|---|---|
| Publica | `UsuarioRegistrado` | `/critico`; activación del registro verificado |
| Publica | `UsuarioEstadoCambiado` | `/critico`; modificación de estado |
| Publica | `DatosBrokerActualizados` | `/critico`; corrección de datos para apertura |
| Publica | `DatosIdentificacionActualizados` | `/critico`; aviso de una versión de identificación |
| Publica | `PreferenciasActualizadas` | `/soporte`; proyección de preferencias e intereses |
| Consume | `UsuarioRestringido`, `RestriccionLevantada` | ms09; restringir o restablecer operaciones |
| Consume | `SuscripcionActivada`, `SuscripcionCancelada` | ms11; proyección de vigencia premium e invalidación de accesos |
| Consume | `CuentaBrokerCreada` | ms05; cuenta externa, estado o datos del rechazo |
| Consume | `CuentaBrokerActualizada`, `ActualizacionBrokerRechazada` | Respuesta de sincronización por `versionDatos` |

El consumo se realiza desde `ms01.eventos` en `/critico`. Los registros inbox deduplican por `eventId`; se descartan actualizaciones antiguas según la fecha de la proyección o versiones que no correspondan a la sincronización vigente. La infraestructura debe proporcionar vhosts, exchange, cola, permisos, bindings y ruta de mensajes rechazados hacia `ms01.eventos.dlq`.

### 5.3. Dependencias síncronas

- **ms08:** envío de códigos mediante `POST /interno/envios/mfa`; participa también en la vinculación y entrega de notificaciones Telegram. Los códigos no se publican en RabbitMQ.
- **ms12:** consulta `GET /interno/asociaciones/vigente` con identificadores de comisionista y cliente para autorizar acceso a fotos; usa caché temporal y deniega si no puede confirmar.
- **inf01:** encamina la API, consulta `/auth/verificar` y fija cabeceras de IP/prefijo. El servicio acepta cabeceras reenviadas con estrategia `framework`.
- **Azure Blob:** carga y lectura de imágenes mediante las propiedades de cuenta, contenedor y SAS.

## 6. Seguridad y tolerancia a fallos

### 6.1. Controles

- Contraseñas de 10 a 72 caracteres, con letras y números; almacenamiento BCrypt de costo 12.
- JWT RS256, validación del emisor y vigencia, roles convertidos a autoridades `ROLE_*`, y comprobación de revocación. Mantener una clave privada estable permite validar tokens entre reinicios y réplicas.
- API sin sesión HTTP de servidor; CSRF deshabilitado en Spring Security. El refresh usa cookie HttpOnly y SameSite=Strict.
- Rutas administrativas restringidas a `ADMINISTRADOR`; rutas de perfil obtienen el usuario del JWT. Las reglas de negocio controlan estados y certificación de comisionistas.
- Límite predeterminado de cinco contraseñas fallidas por correo, veinte por IP, ventana y bloqueo de quince minutos; tres intentos por código y sesenta segundos entre reenvíos.
- Validación Jakarta de DTO, teléfonos E.164, países ISO alfa-3, enumeraciones, importes y coherencia de preferencias. Restricciones SQL refuerzan integridad y unicidad.
- Protección criptográfica del documento, hashes de refresh y HMAC de códigos; los eventos de identificación transmiten nombres de campos, sin sus valores.

**Frontera de confianza interna:** Spring Security configura `/interno/**` con `permitAll`; estas rutas dependen del aislamiento de la red backend y del bloqueo de publicación en inf01. No implementan autenticación de servicio dentro de ms01. Por ello, el puerto directo debe exponerse únicamente a redes confiables. Las cabeceras reenviadas y `X-Real-IP` deben provenir del proxy confiable.

### 6.2. Errores y recuperación

El advice HTTP traduce errores de negocio y validación a RFC 9457 (`application/problem+json`). Los errores de campo incluyen `errores`; algunos errores de códigos incluyen `intentosRestantes`. Los límites temporales gestionados por `DemasiadosIntentosException` agregan `Retry-After` y `reintentarEn`.

| HTTP | Situación representativa |
|---|---|
| 400 | JSON, parámetros o reglas de entrada inválidos |
| 401 | Credenciales, código o sesión inválidos o vencidos |
| 403 | Cuenta sin verificar/inactiva, operación no autorizada o rol insuficiente |
| 404 | Usuario, vínculo o recurso no disponible |
| 409 | Correo/documento duplicado, regla administrativa o edición en conflicto |
| 413, 415, 422 | Foto excesiva, formato no permitido o contenido inválido |
| 429 | Intentos, frecuencia o cantidad de envíos excedidos |
| 503 | Envío de código o almacenamiento de imágenes no disponible |

La publicación es **al menos una vez**: solo se marca `publicado_en` después de recibir confirmación. Un fallo deja eventos para la siguiente ejecución y puede producir reentregas; los consumidores deben deduplicar. Los grupos de eventos de cada vhost se confirman por separado. El consumidor usa prefetch 10, dos reintentos configurados con espera inicial de un segundo y multiplicador 2; los mensajes fuera de contrato se rechazan sin reencolado ordinario.

RabbitMQ está excluido del indicador de salud porque el outbox conserva los eventos durante indisponibilidad. Un fallo de ms08 invalida el código que no pudo enviarse y devuelve `503`. La ausencia de SAS impide cargar fotos; los SVG por cargar se recuperan mediante reconciliación. La autorización de foto por asociación falla cerrada ante errores de ms12.

## 7. Pruebas, operación y mantenimiento

### 7.1. Calidad y pruebas

Ejecutar desde la raíz; en Linux/macOS sustituir `mvnw.cmd` por `./mvnw`:

```powershell
.\mvnw.cmd -B test
.\mvnw.cmd -B compile checkstyle:check pmd:check
.\mvnw.cmd -B verify
```

[Makefile](Makefile) ofrece `make pruebas`, `make lint`, `make calidad` y `make integracion`. `verify` combina compilación con advertencias como error, Checkstyle, PMD, pruebas y umbral JaCoCo de cobertura de líneas del 80 % a nivel del conjunto; excluye del umbral la clase de arranque. El reporte se genera en `target/site/jacoco/index.html`.

Las pruebas cubren servicios, seguridad de tokens, almacenes Redis, eventos, controladores, cifrado, migraciones e imágenes. La colección [Postman](postman/ms01-identidad.postman_collection.json) permite ejercitar flujos HTTP con ms01 y un ms08 simulado:

```powershell
npx -y newman run postman/ms01-identidad.postman_collection.json -e postman/local.postman_environment.json --env-var baseUrl=http://localhost:8080 --env-var ms08Url=http://localhost:3108
```

Para ese entorno, configurar administrador inicial según el correo esperado por la colección, teléfono válido, `TELEGRAM_ACTIVO=true`, usuario de bot y `MS01_REENVIO_ESPERA=3s`. Estos ajustes corresponden al entorno de pruebas.

El workflow [calidad.yml](.github/workflows/calidad.yml) ejecuta `make calidad` en PR hacia `main` con Temurin 17. [cd.yml](.github/workflows/cd.yml) construye la imagen al publicar en `main`, recrea ms01 con el Compose externo y consulta salud en `127.0.0.1:8101` hasta cuarenta veces, cada tres segundos.

### 7.2. Monitoreo y logs

La exposición Actuator se limita a `health`. Revisar conjuntamente:

- Salud HTTP, conexión a PostgreSQL y Redis, y arranque correcto de Flyway.
- Cantidad y antigüedad de eventos outbox sin publicar, tamaño de cola y DLQ; un `UP` no acredita conectividad RabbitMQ.
- Logs del publicador y consumidor, errores de envío MFA, almacenamiento y reconciliación de avatares.
- Logger `auditoria`, que registra acciones y denegaciones; evitar añadir contraseñas, códigos, tokens, documentos, direcciones o cuerpos con datos personales a los logs.

```sql
-- Ejecutar con acceso autorizado a bd_identidad
SELECT count(*) AS pendientes, min(creado_en) AS mas_antiguo
FROM outbox
WHERE publicado_en IS NULL;
```

### 7.3. Diagnóstico

| Síntoma | Comprobación y acción |
|---|---|
| No arranca por cifrado | Verificar presencia del secreto persistente, sin reemplazar el utilizado por los datos existentes |
| Error de esquema/Flyway | Revisar conexión, permisos e historial de migraciones; no alterar migraciones ya aplicadas |
| No llega el código / 503 | Verificar URL, timeout, conectividad y respuesta de ms08 y del canal configurado |
| Cookie no se envía en local | Usar `/auth` y `MS01_COOKIE_SEGURA=false` en HTTP local |
| JWT inválido después de reiniciar | Configurar la misma clave RSA persistente y revisar emisor, reloj y revocaciones |
| Respuesta 429 | Respetar la espera indicada y revisar límites de usuario/IP y reenvío |
| Outbox crece | Revisar ambos vhosts, exchange, permisos, conexiones y confirmaciones; comprobar bindings de los consumidores |
| Eventos en DLQ | Inspeccionar contrato y causa sin divulgar datos personales; corregir y reentregar bajo control, conservando `eventId` |
| Foto rechazada | Verificar PNG, dimensiones, transparencia, tamaño y frecuencia de carga |
| Avatar devuelve 503 | Revisar configuración/SAS y acceso al contenedor privado |
| Comisionista no accede a foto | Verificar asociación vigente y conectividad con ms12 |
| Identificación sigue PENDIENTE | Correlacionar outbox, entrega a ms05 y respuesta con la misma `versionDatos` |

### 7.4. Mantenimiento

Respaldar PostgreSQL, objetos de avatares y secretos de cifrado/firma mediante los mecanismos del entorno de despliegue. Preservar el estado de revocación de Redis evita perder invalidaciones todavía vigentes. La restauración debe mantener coherencia entre datos, claves y objetos. Los cambios de esquema se incorporan con nuevas migraciones; antes de desplegar, ejecutar calidad y validar los flujos afectados con dependencias configuradas. La rotación del secreto de documento requiere recifrado planificado: cambiar únicamente la variable hace ilegibles los valores existentes.
