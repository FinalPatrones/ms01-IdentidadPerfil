# 27-oct-2026 · Código de verificación y MFA por correo

Rama: `feat/ms01/autenticacion/mfa-por-correo` (desde `main`).

## Hallazgo

En producción el reenvío del código respondía 503. Log de ms01:

```
Fallo el envío del código MFA: 503 … "Canal sms no configurado: falta TWILIO_SMS_FROM"
```

`MS01_MFA_CANAL` no llegaba a `ms01.env` en la VPS, y ms01 usaba su valor por defecto, `sms`. Consulta a la API de Twilio (solo lectura) el 27-oct:
- cuenta **Trial**;
- 0 números propios y 0 números verificados;
- saldo 0.

Con esa cuenta el SMS no puede funcionar. WhatsApp sandbox sí funciona, pero el usuario tiene que escribir al sandbox antes, y solo durante 24 h. No sirve para usuarios reales.

## Decisión

- El código va **por correo**: `MS01_MFA_CANAL=correo`, que ahora también es el **valor por defecto**. Así funciona aunque la variable no llegue a la VPS.
- **Destino:**
  - con `correo`, el código va a `usuario.correo`, enmascarado `an***@ejemplo.com`;
  - con `sms` o `whatsapp`, va al teléfono, como antes.
- **Verificación (HU-06 CA2):** con `correo` se verifica el correo, y el teléfono queda registrado sin verificar. El CA2 admite "correo o teléfono" y HU-10 pide "MFA por correo o SMS".
- **Mensajes:** el 403 del login dice "Verifique su cuenta…", sin mencionar el teléfono. La documentación OpenAPI y el contrato se actualizaron.
- **Dependencia:** ms08 debe aceptar `canal: "correo"` (rama `feat/ms08/notificaciones/envio-correo-y-whatsapp`) y tener `RESEND_API_KEY` y `RESEND_FROM`.

## Verificación

- `make calidad`: 93 pruebas sin fallos, 0 violaciones de Checkstyle, PMD correcto, cobertura cumplida, BUILD SUCCESS.
- `make integracion` contra ms01 local (PostgreSQL y Redis en contenedores) y ms08 de la rama del correo en modo simulado: 34 peticiones y 37 aserciones, sin fallos.
  - ms08 registró los 3 códigos por `correo` a `an***@ejemplo.com`.
  - La colección ya no fija el teléfono: lee el canal de la respuesta del registro y consulta el buzón con el correo o el teléfono, según corresponda.
