# 27-oct-2026 · Registro con datos del bróker, verificación del teléfono y publicador del outbox

Rama: `feat/ms01/registro/datos-broker-y-verificacion` (desde `main`, `0d82e4c`). S3-05 (AUD-133) y, en parte, S3-04 (AUD-132) y S3-03 (AUD-131) · HU-06 CA1–CA4, HU-08 · RF-01, RF-02 · CU-08.

## Decisiones (aprobadas por arquitectura el 27 oct)

1. **ms01 es dueño de los datos del bróker.** Se aprobó tal cual la propuesta de `2026-10-26-datos-minimos-registro.md`: tablas en 3FN, `UsuarioRegistrado` sin datos personales del bróker y `GET /interno/usuarios/{id}/datos-broker` para ms05. `DatosIdentificacionActualizados` (corrección tras un rechazo) **queda para después**.
2. **La cuenta nace `PENDIENTE_VERIFICACION`** (HU-06 CA2). El registro envía un código al teléfono. `POST /auth/registro/verificar` lo valida, pasa la cuenta a `ACTIVO` y **solo entonces** escribe `UsuarioRegistrado` en el outbox. Así ms05 no abre cuentas en Alpaca para teléfonos sin verificar.
3. **El código de verificación reutiliza el mecanismo del MFA:** `CodigosMfa` (HMAC con pimienta), `mfa:{userId}` en db05 y `POST /interno/envios/mfa` de ms08. No se mezclan con los de login porque:
   - una cuenta pendiente no puede iniciar sesión (403);
   - `POST /auth/mfa/verificar` rechaza cuentas pendientes aunque tengan un código vigente.
4. **Límite de envíos:** clave nueva `mfa:envios:{userId}` (INCR + TTL de la ventana). Por defecto 5 envíos cada 15 min (`MS01_REGISTRO_ENVIOS_MAXIMOS`, `MS01_REGISTRO_VENTANA_ENVIOS`).
5. **`POST /auth/registro/reenviar` responde siempre 202**, exista o no el correo. En el registro el 409 sigue siendo aceptado por el contrato.
6. **Si ms08 falla al registrar,** la cuenta ya quedó creada: se responde 201 con `verificacion.enviado = false` y el usuario usa el reenvío. Así no se pierde el registro por una caída de ms08.
7. **IP de la firma:** sale de `X-Real-IP` (inf01 la fija con `$remote_addr`) y, si falta, de la del socket. La versión del acuerdo es la configurada (`MS01_VERSION_ACUERDO_CLIENTE`), no la que mande el navegador.
8. **Documento único** (tipo + número): un documento abre una sola cuenta (409).
9. **Publicador del outbox en ms01 (plantilla Java de S3-03).** Se hizo aquí, con acuerdo de arquitectura; Carlos (AUD-131) puede copiarlo a ms04 y ms06.
   - Cada segundo toma hasta 100 pendientes con `FOR UPDATE SKIP LOCKED`.
   - Los publica en `/critico` → `acciones.eventos`, con clave = tipo y `message_id` = `eventId`, persistentes.
   - Espera `waitForConfirmsOrDie` (confirms simples) y solo entonces marca `publicado_en`.
   - Si inf02 no confirma, no marca nada y reintenta.
10. **RabbitMQ no cuenta para `/actuator/health`** (`management.health.rabbit.enabled=false`). Si inf02 cae, los eventos esperan en db01; no debe fallar el despliegue ni reiniciarse el contenedor.
11. **Sobre v1 de los contratos** (`ProyectoFinal/docs/arquitectura/contratos-eventos.md` §1.2): `FabricaEventos` agrega `version: 1` y `productor: "ms01"`, que faltaban.

## Qué cambió

- **Migración `V2__registro_broker_y_verificacion.sql`:**
  - estado `PENDIENTE_VERIFICACION`;
  - catálogos `tipo_documento`, `origen_fondos`, `acuerdo` y `nivel_experiencia`;
  - `usuario_identificacion` (índice único del documento), `usuario_direccion`, `usuario_declaraciones` y `usuario_origen_fondos`;
  - `aceptacion_acuerdo`, `perfil`, `interes_mercado` e `interes_sector`.
- **Dominio:**
  - `DatosBroker`, una entidad sobre tres tablas con `@SecondaryTable` más la colección de origen de fondos;
  - `Perfil` con intereses;
  - `AceptacionAcuerdo`;
  - `Usuario.activar()`.
- **Servicios:**
  - `RegistroServicio` reescrito: valida la edad mínima y el documento repetido, y hace todo en una transacción;
  - `VerificacionContactoServicio` y `DatosBrokerServicio` nuevos;
  - `AutenticacionServicio` bloquea las cuentas pendientes.
- **Web:**
  - DTO del registro con bloques anidados y validación de países (`@PaisIso3`, contra la lista ISO del JDK);
  - endpoints `/auth/registro/verificar`, `/auth/registro/reenviar` y `/interno/usuarios/{id}/datos-broker`;
  - errores 403, 404 y 429 nuevos.
- **Eventos:** `FabricaEventos`, `PublicadorOutbox`, `PropiedadesOutbox` y `ProgramacionConfig` (`@EnableScheduling`, se apaga con `MS01_OUTBOX_HABILITADO=false`).
- **Dependencia:** `spring-boot-starter-amqp`.

## Correcciones durante el trabajo

- **Jackson 3 rechaza un primitivo ausente** (`FAIL_ON_NULL_FOR_PRIMITIVES` viene activo): con `boolean aceptaAcuerdoCliente`, un cuerpo sin ese campo daba "El cuerpo no es un JSON válido" en lugar del error por campo. Se cambió a `Boolean` con `@NotNull @AssertTrue`. Las declaraciones ya eran `Boolean`.
- **PMD:**
  - constantes con el mismo nombre que métodos en `DatosBroker`;
  - campo del controlador interno con el mismo nombre que su método;
  - `DocumentoYaRegistradoException` sin causa;
  - IP fijas en las pruebas, que pasaron a `Fixtures.IP` y `Fixtures.IP_LOCAL`.

  Corregidos.
- **Checkstyle:** una línea de 121 caracteres.
- **Postman:** la aserción "no devuelve el documento" buscaba sus dígitos en el texto de la respuesta y chocaba con el `Date.now()` del correo. Ahora el documento es aleatorio y se verifica que no aparezcan las llaves (`identificacion`, `numeroDocumento`…).

## Verificación

- **`./mvnw verify`: BUILD SUCCESS.**
  - 85 pruebas, 0 fallos;
  - 0 violaciones de Checkstyle y de PMD;
  - cobertura: instrucciones 97,2 %, líneas 96,4 %, ramas 85,4 %.
- **Integración local con contenedores temporales** (PostgreSQL 17, Redis 7 y RabbitMQ 4 con la topología de inf05: vhost `/critico`, exchange `acciones.eventos`, cola `ms05.eventos` enlazada a `UsuarioRegistrado`, usuario `ms01` solo con `write ^acciones\.eventos$`), con ms08 real en modo simulado:
  - Flyway aplicó V1 y V2 y Hibernate validó el esquema (`ddl-auto=validate`).
  - Postman: 32 peticiones, 34 aserciones, 0 fallos.
  - En RabbitMQ, `ms05.eventos` recibió un `UsuarioRegistrado` por usuario verificado, con `message_id` = `eventId`, `version: 1`, `productor: ms01`, persistente y sin datos del bróker. En db01 los eventos quedaron con `publicado_en`.
  - **inf02 caído:** con RabbitMQ en pausa, el registro y la verificación respondieron 201 y 200. El evento quedó pendiente en db01 (log "inf02 no confirmó el lote") y salió al reanudar RabbitMQ.
  - Ese lote llegó **dos veces con el mismo `eventId`**: el primer envío alcanzó a entrar, pero la confirmación no llegó a tiempo. Es la entrega "al menos una vez" esperada; el inbox de ms05 debe deduplicar.
  - Los logs de ms01 no contienen la contraseña, el documento, la fecha de nacimiento ni la dirección.

## Pendiente

- `DatosIdentificacionActualizados` y la corrección de datos tras un rechazo del bróker (HU-08 CA3).
- `GET/PUT /usuarios/me/intereses` (el registro ya guarda los intereses).
- El publicador solo publica en `/critico`. `PreferenciasActualizadas` va a `/soporte`: cuando exista, hay que enrutar por vhost (segunda `ConnectionFactory` o una columna `vhost` en `outbox`).
- Cifrado en reposo del número de documento (`pgcrypto` o cifrado en la aplicación con llave en Infisical `/ms01`).
- `tax_id_type` de Alpaca para la cédula colombiana y la traducción de `origen_fondos` a `funding_source` (ms05, S3-06).
- Actualizar el diagrama de `ProyectoFinal/docs/EntidadRelación/ms01-IdentidadPerfil/` con las tablas de V2.
