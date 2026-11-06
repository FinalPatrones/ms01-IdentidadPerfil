# 2026-11-05 · Vinculación con Telegram (ext08)

- **Tabla:** `usuario_telegram` (`V6`), con `chat_id` único: una cuenta de Telegram, un usuario. Reasignarla responde 409; hay que desvincular primero.
- **Token:** 24 bytes aleatorios, en db05 solo su SHA-256 con TTL de 10 min. Se consume con `GETDEL`, aunque luego el chat esté ocupado.
- **Enlaces anteriores:** siguen válidos hasta vencer. Son del mismo usuario, así que no hay riesgo.
- **Apagado (`TELEGRAM_ACTIVO=false`):** enlace, vinculación y chat responden 404; las preferencias ocultan el canal sin borrarlo. Si el usuario guarda con el canal apagado, sus filas de Telegram se reemplazan.
- **Elegir el canal sin vínculo:** 400 con `errores.notificaciones`.
- **Desvincular:** quita el canal y publica E02 solo si cambiaron las preferencias.
- **Hallazgo:** las migraciones saltan de `V3` a `V5`; se usa `V6` y no se toca ese hueco.

Ver `ProyectoFinal/docs/apuntes/2026-11-05-telegram.md`.
