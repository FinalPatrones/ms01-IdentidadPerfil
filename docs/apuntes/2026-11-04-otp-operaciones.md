# 2026-11-04 · Código de un solo uso para operaciones sensibles (OTP)

Rama `feat/ms01/identidad/otp-operaciones` (desde `main` con el PR #3). Tareas: **AUD-195** (S4-02c, ms01 + ms08) y el lado ms01 de **AUD-218** (apoyo de AUD-144, depósito y retiro en ms06). HU-10 CA4 · HU-33 · RF-35 · CU-22.

## Qué se hizo

| Pieza | Detalle |
|---|---|
| `POST /interno/usuarios/{id}/otp` | Genera el código, guarda su HMAC con TTL en db05 y lo envía por ms08 (`/interno/envios/mfa`, sin cambios en ms08) al canal del MFA. 202 con canal, destino enmascarado y vigencia. |
| `POST /interno/usuarios/{id}/otp/verificar` | Valida y consume el código. 204 / 401 (`intentosRestantes`) / 401 vencido / 429 agotado. |
| `OperacionSensible` | `DEPOSITO`, `RETIRO`. Cada una con su almacén (`otp:deposito:*`, `otp:retiro:*`), por eso un código de depósito no sirve para un retiro ni para el login. |
| `CodigosMfa.hash(id, código, contexto)` | HMAC de `id:OPERACION:referencia:código`. |
| `AlmacenMfa.consumir` | `DEL` del código que devuelve si lo borró este llamado. |
| `OtpOperacionServicio` | Las mismas reglas del MFA: vigencia, intentos, espera entre envíos, envíos por ventana, borrar el código si ms08 falla. |

## Decisiones

- **Se reutiliza el MFA en lugar de inventar otro mecanismo** (lo pide la tarea): mismas propiedades (`MS01_MFA_VIGENCIA`, `MS01_MFA_INTENTOS_MAXIMOS`, `MS01_REENVIO_ESPERA`, `MS01_REGISTRO_ENVIOS_MAXIMOS`), mismo envío por ms08 y mismas excepciones, así el `ManejadorErrores` ya sabía responder.
- **Lo piden y lo validan los servicios, no el frontend.** El criterio de AUD-195 es "ms06 puede pedir y validar un OTP": los endpoints van en `/interno/` (red backend, sin JWT, como los demás internos). El frontend habla solo con ms06 (`POST /api/fondos/otp`), que ya conoce el usuario por inf01.
- **El código queda atado a una referencia** que pone quien lo pide (ms06 manda el monto, `USD:150.00`). Si el usuario pide el código para USD 100 y luego cambia el monto, el código no sirve. Una referencia distinta cuenta como código incorrecto (suma un intento), para no dar un oráculo de montos.
- **Un solo uso de verdad:** al coincidir el hash se hace `DEL` y solo el llamado que lo borró pasa; dos verificaciones simultáneas con el código correcto no autorizan dos operaciones.
- **Solo cuentas ACTIVO** piden o validan (403 en otro caso). `OPERACIONES_RESTRINGIDAS` "consulta, pero no opera" (HU-07 CA3): mover dinero es operar. Se revisa también al validar, por si la cuenta se restringió entre el envío y la validación.
- **Llaves:** la tarea sugería `otp:{userId}:{operacion}`; quedaron `otp:{operacion}:{userId}` para reutilizar `RedisAlmacenMfa` (prefijo + id) sin otra implementación. Mismo contenido, otro orden.
- **El código nunca se registra:** el DTO de verificación sobrescribe `toString`, el log de auditoría anota solo `otp-emitido`, `otp-usado` y `otp-agotado` con usuario y operación, y la respuesta 202 no lo trae.
- **ms08 no se tocó:** el texto que llega al usuario es el del MFA ("tu código de verificación"). Queda en el backlog pedir un texto con la operación y el monto.

## Verificación

- `make calidad`: `javac -Werror`, Checkstyle y PMD sin hallazgos; **216 pruebas** en verde; **cobertura de líneas 94,56 %**. Nuevas: `OtpOperacionServicioTest` (10), `OtpInternoControladorTest` (6), y casos en `CodigosMfaTest` y `RedisAlmacenMfaTest`.
- **Postman** (`make integracion`, ms01 con Postgres y Redis temporales y ms08 en modo simulado): 118 peticiones, 167 aserciones, 0 fallas. 15 peticiones nuevas: operación y referencia inválidas (400), solicitud (202 sin el código en la respuesta), segunda solicitud inmediata (429 con `Retry-After`), otro monto (401 con intentos), otra operación (401), correcto (204), reuso (401), intentos agotados (429), usuario inexistente (404) y cuenta restringida (403). La especificación OpenAPI incluye las dos rutas.
- **Búsqueda en los logs:** los 22 códigos que ms08 (simulado) envió en las corridas de ms01 y ms06 se buscaron en los logs de ms01 y ms06: no aparecen. En db05 solo quedan `otp:*:envios:*` (el código se borra al usarse o agotarse).
