# Usuarios de prueba sin verificación en dos pasos (14-nov)

## Qué se pidió

Poder hacer pruebas con cuentas que no exijan el código (2FA) en las acciones restringidas,
manejado desde la administración: una persona llena el registro, sale cuando le piden el
código, el administrador le apaga la verificación y ya puede entrar sin confirmar. Cuando se
le vuelve a exigir, no debe poder entrar sin el código.

## Qué se hizo

- **V9:** `usuario.mfa_exento BOOLEAN NOT NULL DEFAULT FALSE`.
- **`PATCH /admin/usuarios/{id}/mfa` `{ exigido }`** (solo ADMINISTRADOR, `ExencionMfaServicio`):
  - `exigido=false`: marca al usuario como exento. Si la cuenta sigue `PENDIENTE_VERIFICACION`,
    la activa sin código con el mismo camino de la verificación (`UsuarioRegistrado` al outbox,
    así ms05 abre la cuenta en Alpaca y ms08 guarda el contacto) y descarta el código pendiente.
  - `exigido=true`: quita la marca y cierra **todas** sus sesiones (`SesionServicio.revocarTodas`:
    refresh tokens y versión de sesión). El siguiente login vuelve a pedir el código.
  - Nadie cambia la suya propia (409). Todo queda en el log `auditoria`
    (`apagar-mfa`, `exigir-mfa`, `login-sin-mfa`, `otp-omitido`).
- **Login:** con la contraseña correcta, un usuario exento recibe 200 con el access token y la
  cookie `ud_refresh` (lo mismo que `/auth/mfa/verificar`); los demás siguen con 202 y el
  desafío. `AutenticacionServicio.iniciarSesion` devuelve `InicioSesion` (desafío o sesión).
- **OTP de operaciones (ms06):** para un exento, `POST /interno/usuarios/{id}/otp` responde 202
  `{ canal: "exento", destino: "" }` sin enviar nada y `…/otp/verificar` responde 204 con
  cualquier código. ms06 no cambia: sigue exigiendo 6 dígitos y el frontend manda `000000`.
- `RespuestaUsuarioAdmin` incluye `mfaExento`.

## Decisiones

- Activar la cuenta pendiente al apagar el 2FA (en vez de dejar entrar a una cuenta
  `PENDIENTE_VERIFICACION`): el resto de servicios exige `ACTIVO` y necesita `UsuarioRegistrado`.
  Al volver a exigir el 2FA la cuenta queda `ACTIVO`, y el código llega al teléfono que registró
  (que nunca se confirmó).
- Se cierra toda sesión al volver a exigirlo para que una sesión abierta sin código no siga viva.
- No hay interruptor por configuración: queda en manos del administrador y en auditoría. Si se
  quiere apagar en producción, una variable `MS01_MFA_EXENCION_HABILITADA` sería el siguiente paso.

## Verificación

- `make calidad`: 271 pruebas, Checkstyle y PMD sin hallazgos, cobertura 95 %.
- Postman contra ms01 local (PostgreSQL y Redis en contenedores, ms08 simulado): 144 peticiones,
  204 aserciones, 0 fallos. Diez peticiones nuevas: registro sin confirmar → 403 → apagar 2FA
  (queda ACTIVO) → login 200 sin código → OTP `exento` y verificación con `000000` → el admin no
  cambia el suyo (409) → exigir 2FA → el token anterior da 401 → login 202 con desafío.
- De paso, la colección se actualizó con `autorizaTratamientoDatos: true` en los registros
  (obligatorio desde V6; sin él todos los registros daban 400).
