# ms01 — Identidad y Perfil

Microservicio de **Acciones UD**, plataforma web de day trading del proyecto final de *Diseño Arquitectural de Software y Patrones* (Universidad Distrital).

| Campo | Valor |
|---|---|
| ID | ms01 |
| Dominio | Cuenta |
| Lenguaje / framework | Java · Spring Boot |
| Almacenamiento | db01 PostgreSQL (`bd_identidad`) · db05 redis-state |
| Contratos | [contratos.md](contratos.md) (borrador) |
| Estado | Registro, login con MFA (código por ms08) y emisión/verificación de JWT RS256; outbox sin publicador todavía |

## Qué hace

Es el **único dueño del agregado usuario**: credenciales, segundo factor (MFA), tokens, roles, estado y perfil. Fusiona en un solo servicio lo que en versiones anteriores eran Auth y Usuarios.

- Registro con datos personales, intereses (mercados y sectores) y nivel (principiante o experimentado).
- Inicio de sesión con contraseña + código de verificación por correo o SMS (MFA), con bloqueo tras N intentos fallidos.
- Emisión de access token y refresh token (JWT firmado), rotación del refresh token y revocación (logout, usuario restringido).
- Verificación de tokens para el gateway (inf01) y publicación de las llaves públicas (JWKS).
- Roles: inversionista, comisionista, administrador, legal/cumplimiento y junta directiva.
- Estado del usuario: activo u **Operaciones Restringidas**.
- Preferencias de notificación, de visualización del portafolio y de operaciones (tipo de orden por defecto, límite diario, doble autorización).
- Marca de usuario premium en el token cuando ms11 activa la suscripción.

## Para qué lo hace

Todos los demás servicios necesitan saber **quién** hace la petición y **qué puede hacer**. Concentrar identidad y perfil en un solo agregado permite que el registro sea una única transacción local (sin coordinar dos servicios) y que la superficie de ataque más sensible del sistema viva en un solo lugar, con los controles de seguridad más estrictos. Los demás servicios reciben los cambios del usuario por eventos y guardan su propia copia, así no dependen de ms01 en cada operación.

## Cómo lo hace

**Stack previsto**

- Spring Boot con **Spring Security** (autenticación, autorización por rol y por método, bcrypt/argon2).
- **Spring Authorization Server** para emitir JWT estándar (OAuth2/OIDC) y exponer el JWKS: cualquier servicio, en cualquier lenguaje, puede validar el token sin consultar a ms01.
- Spring Data JPA sobre PostgreSQL y Spring Data Redis para MFA y lista de revocación.
- Spring AMQP para publicar en RabbitMQ (inf02, vhost `/critico`).

**Flujo de login con MFA**

1. `POST /auth/login` valida credenciales y genera un código MFA.
2. El código se guarda **como hash con TTL** en db05 (`mfa:{userId}`) y se cuentan los intentos (`mfa:intentos:{userId}`).
3. ms01 pide el envío a ms08 por el endpoint interno síncrono `POST /interno/envios/mfa`. **El código nunca pasa por RabbitMQ**: no queda en colas, DLQ ni auditoría.
4. `POST /auth/mfa/verificar` compara el hash y entrega access + refresh token.

**Revocación:** el `jti` de los tokens revocados se guarda en db05 (`jwt:deny:{jti}`) con expiración igual a la del token.

**Publicación de eventos:** patrón **outbox transaccional**. El evento se guarda en la tabla outbox de `bd_identidad` en la misma transacción que el cambio; un proceso aparte lo publica en inf02. Si RabbitMQ no está disponible, el evento espera en la base.

**Datos**

| Almacén | Contenido |
|---|---|
| db01 · `bd_identidad` | usuarios, credenciales (hash), roles, perfil, intereses, preferencias, outbox |
| db05 | `mfa:{userId}`, `mfa:intentos:{userId}`, `jwt:deny:{jti}` |

**Eventos**

- Publica: `UsuarioRegistrado`, `PreferenciasActualizadas`, `UsuarioEstadoCambiado`.
- Consume: `UsuarioRestringido` y `RestriccionLevantada` (ms09), `SuscripcionActivada` y `SuscripcionCancelada` (ms11), `CuentaBrokerCreada` (ms05).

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

- **PV-06:** mecanismo de validación del JWT en inf01 (`auth_request` contra `/auth/verificar`, OpenResty o validación en cada servicio con el JWKS). Nginx open source no valida JWT por sí solo.
- Alternativa de no construir: Keycloak como proveedor de identidad, dejando en ms01 solo el perfil.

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
./mvnw spring-boot:run   # http://localhost:8080
```

### Variables de entorno

En la VPS, las de conexión llegan en `ms01.datos.env` (rol `bases_datos` de inf05); las propias llegan en `ms01.env`, que escribe el rol `secretos_servicios` de inf05 desde Infisical (`/compartidos` y `/ms01`).

| Variable | Por defecto | Uso |
|---|---|---|
| `JDBC_DATABASE_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `localhost:5432/bd_identidad`, `ms01`, vacío | db01. |
| `REDIS_STATE_URL` | `redis://localhost:6379/0` | db05: `mfa:{userId}`, `mfa:intentos:{userId}`. |
| `MS08_URL`, `MS08_TIMEOUT` | `http://ms08:3000`, `5s` | Envío síncrono del código MFA. |
| `MS01_JWT_LLAVE_PRIVADA` | vacío | PEM PKCS#8 RSA. Vacío: llave temporal (los tokens mueren al reiniciar). |
| `MS01_JWT_EMISOR`, `MS01_JWT_DURACION` | `acciones-ud-ms01`, `15m` | Claim `iss` y vigencia del access token. |
| `MS01_MFA_PIMIENTA` | `SECRET_APP` | Secreto del HMAC del código. Por defecto es `SECRET_APP`, el secreto común (Infisical `/compartidos`); si ninguno está, aleatoria por arranque. |
| `MS01_MFA_VIGENCIA`, `MS01_MFA_INTENTOS_MAXIMOS` | `5m`, `5` | Vigencia del código e intentos antes de invalidarlo. |
| `MS01_MFA_CANAL` | `correo` | Canal de ms08 para el código: `correo` (a la dirección del usuario), `sms` o `whatsapp` (a su teléfono). `correo` mientras Twilio esté en Trial: SMS no envía texto propio y el sandbox de WhatsApp exige que el usuario escriba antes. |

### Calidad

```bash
make calidad    # = ./mvnw verify: javac -Werror, pruebas, Checkstyle, PMD y cobertura JaCoCo >= 80 %
make lint       # solo compilación, Checkstyle y PMD
```

Lo mismo corre en `.github/workflows/calidad.yml` en cada PR hacia `main` (servidores de GitHub).

Reglas en `config/checkstyle.xml` y `config/pmd.xml`; reporte de cobertura en `target/site/jacoco/index.html`.

### Pruebas de integración (Postman)

`postman/ms01-identidad.postman_collection.json` recorre registro → login → lectura del código en el buzón de ms08 simulado → verificación MFA → `GET /auth/verificar`, más los casos de error (409, 400, 401, 429).

```bash
make integracion MS01_URL=http://localhost:8080 MS08_URL=http://localhost:3108
```

## Referencias

- Catálogo de arquitectura, sección 2.1 (repositorio de documentación del proyecto).
- [contratos.md](contratos.md)
