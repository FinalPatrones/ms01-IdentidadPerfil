# ms01 — Identidad y Perfil

Microservicio de **Acciones UD**, plataforma web de day trading del proyecto final de *Diseño Arquitectural de Software y Patrones* (Universidad Distrital).

| Campo | Valor |
|---|---|
| ID | ms01 |
| Dominio | Cuenta |
| Lenguaje / framework | Java · Spring Boot |
| Almacenamiento | db01 PostgreSQL (`bd_identidad`) · db05 redis-state |
| Contratos | [contratos.md](contratos.md) (borrador) |
| Estado | Esqueleto del framework inicializado; sin lógica de negocio |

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

Esqueleto generado con Spring Initializr: Spring Boot 4.1.1, Maven, Java 17 (dependencias iniciales: web, security, validation, actuator). Las demás librerías del stack previsto se agregan cuando se implementen.

```bash
./mvnw test              # pruebas
./mvnw spring-boot:run   # levanta el servicio en http://localhost:8080
```

Requiere JDK 17 o superior.

## Referencias

- Catálogo de arquitectura, sección 2.1 (repositorio de documentación del proyecto).
- [contratos.md](contratos.md)
