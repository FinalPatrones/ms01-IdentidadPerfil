# 26-oct-2026 · Canal del MFA configurable y claim `nombre`

Rama: `feat/ms01/autenticacion/mfa-whatsapp-y-calidad` (desde `main`, después del merge de `feat/ms01/autenticacion/registro-login-mfa-jwt`).

## Decisiones

1. **`MS01_MFA_CANAL` (`sms` | `whatsapp`, por defecto `sms`).** La cuenta de Twilio es Trial: por SMS solo permite plantillas predefinidas de Twilio (error 572006), no un texto con nuestro código; por WhatsApp sandbox sí permite texto libre dentro de la sesión de 24 h que abre el usuario al escribir `join <palabra>` al +14155238886. En producción se configura `whatsapp` (Infisical `/ms01`) hasta que la cuenta se actualice. Un valor distinto impide arrancar.
2. **Claim `nombre`** (nombre y apellido) en el access token, para que el frontend muestre al usuario sin pedir `/usuarios/me`, que aún no existe.
3. **Se trasladaron a esta rama** los cambios que quedaron sin commit después del merge: `Makefile`, `.github/workflows/calidad.yml`, la pimienta MFA desde `SECRET_APP` y la documentación.

## Verificación

- `make calidad`: 55 pruebas, 0 violaciones de Checkstyle/PMD, cobertura ≥ 80 %.
- Postman (`make integracion`) contra ms01 + ms08 simulado: 22/22, con el canal `whatsapp` y el claim `nombre` verificados.
- Por el gateway local (inf01) y el frontend: flujo completo en navegador.
