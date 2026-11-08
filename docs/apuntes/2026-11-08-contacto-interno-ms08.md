# Contacto interno para ms08

8-nov-2026 · AUD-157 (S5-02) · rama `feat/ms01/notificaciones/contacto-interno`

## Qué se hizo

`GET /interno/usuarios/{id}/contacto` responde `{ usuarioId, nombre, correo, telefono }` o 404, en la red backend y sin JWT, igual que los demás `/interno/*`. Lo atienden `ContactoServicio`, que lee el primario, y `ContactoInternoControlador`. El `toString()` del registro no expone el correo ni el teléfono.

## Por qué

ms08 avisa a cada usuario por su canal preferido. Replica el correo y el teléfono de `UsuarioRegistrado`, pero ese evento llega una sola vez: los usuarios registrados antes de que existiera el consumidor de ms08 no están en su réplica. Sin una fuente, sus eventos irían a la DLQ.

`GET /interno/usuarios/{id}/datos-broker` ya trae el contacto, pero también el documento descifrado, las declaraciones y los acuerdos. ms08 no los necesita, así que se agregó un endpoint con lo mínimo.

## Cómo se verificó

- `./mvnw verify`: compilación con `-Werror`, Checkstyle y PMD sin violaciones, 247 pruebas sin fallas y cobertura de JaCoCo del 95 %.
- Pruebas nuevas:
  - `ContactoServicioTest`: datos y usuario inexistente.
  - `ContactoInternoControladorTest`: 200 sin token y 404.
- Postman: se agregaron "Contacto para ms08 (interno)" y "Contacto de un usuario inexistente" después de los datos del bróker. No se corrió la colección completa (necesita ms01 con PostgreSQL, Redis y ms08 simulado).
