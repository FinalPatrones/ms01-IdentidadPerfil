# 26-oct-2026 · Datos mínimos del registro para la cuenta en el bróker

Rama: `docs/ms01/registro/datos-minimos-broker` (desde `main`). S3-04, S3-05 · HU-06 CA1, HU-08 · RF-01, RF-02 · CU-08.
Análisis completo y decisiones propuestas: `ProyectoFinal/docs/apuntes/2026-10-26-datos-minimos-registro-broker.md`.

## Hallazgo

`POST /auth/registro` recibe `{ nombre, apellido, correo, telefono, contrasena }`. Con eso ms05 no puede abrir la cuenta en Alpaca: la Broker API exige además:

- identificación;
- dirección;
- declaraciones regulatorias;
- firma del acuerdo de cliente, con fecha e IP.

La casilla de términos del frontend no llega a ms01.

## Qué le toca a ms01 (si se aprueba la propuesta)

1. **Migración `V2`** (no tocar `V1`), con tablas en 3FN:
   - `usuario_identificacion`: tipo y número de documento, fecha de nacimiento, países de ciudadanía, nacimiento y residencia fiscal.
   - `usuario_direccion`: línea, ciudad, departamento o estado, código postal y país.
   - `usuario_origen_fondos`: N filas por usuario, con valores de catálogo.
   - `usuario_declaraciones`: las cuatro declaraciones sí/no.
   - `aceptacion_acuerdo`: acuerdo, versión, `firmado_en` (hora del servidor) e `ip`.
   - Además, intereses y perfil (pendiente de S3-04).
2. **Ampliar el DTO de `POST /auth/registro`**, con estas validaciones:
   - mayor de 18 años;
   - países en ISO 3166-1 alfa-3;
   - origen de fondos y tipo de documento dentro de su catálogo;
   - aceptación obligatoria del acuerdo.

   Guardar todo en **la misma transacción** que el usuario y la fila del outbox.
3. **IP de la firma** desde `X-Real-IP` (la pone inf01 con `$remote_addr`). Nunca desde el cuerpo de la petición.
4. **`UsuarioRegistrado` se queda como está:** sin documento, sin fecha de nacimiento y sin dirección, porque el evento llega a `/soporte`.
5. **Endpoint nuevo `GET /interno/usuarios/{id}/datos-broker`** (solo red `backend`, para ms05). Devuelve los bloques que necesita Alpaca. Agregarlo a `contratos.md`.
6. **Corrección de datos (HU-08 CA3):** endpoint para que el usuario corrija su identificación o su dirección y evento **nuevo** `DatosIdentificacionActualizados` (`/critico` → ms05). Es una propuesta: falta agregarlo al catálogo de eventos.
7. **Protección:**
   - estos campos no van a los logs (revisar `toString()` de entidades y DTO, y los mensajes de validación);
   - se enmascaran en `GET /usuarios/me`;
   - pendiente evaluar cifrado en reposo del número de documento.

## Pendiente de decidir

- [x] Aprobación de arquitectura (27 oct): ms01 dueño de los datos y endpoint interno, aprobados tal cual; `DatosIdentificacionActualizados` queda para después. Implementado en `feat/ms01/registro/datos-broker-y-verificacion` (ver `2026-10-27-registro-broker-verificacion-outbox.md`).
- [ ] `tax_id_type` que acepta Alpaca para una cédula colombiana (lo confirma S3-06 en el sandbox).
- [ ] Cifrado en reposo del documento: `pgcrypto` o cifrado en la aplicación con llave en Infisical `/ms01`.
