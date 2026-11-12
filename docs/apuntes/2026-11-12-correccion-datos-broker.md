# Corrección de los datos que rechaza Alpaca — 12 nov 2026

## Hallazgo

En producción había 3 usuarios con la cuenta rechazada en Alpaca:

- uno por "Bogotá D.C." (puntuación en `state`);
- dos por el acuerdo `habeas_datos`.

ms05 no avisaba el rechazo, así que `perfil.cuenta_broker_estado` quedaba vacío y la app nunca le decía al usuario que no tenía cuenta. Sus depósitos se revertían sin que supiera por qué. Además, `PATCH /usuarios/me` remitía la corrección de los datos del bróker a "otra vía, pendiente".

Los dos errores de mapeo se corrigen en ms05 (FinalPatrones/ms05-Ejecucion#9). Este cambio cubre los rechazos que sí dependen del usuario: un documento inválido, una dirección rara o un correo ya usado en el bróker.

## Decisión

- **Sin evento nuevo para el rechazo.** Se reutiliza E15 (`CuentaBrokerCreada`), que en el contrato ya preveía `REJECTED` y `motivo`. ms05 agrega:
  - `campos`: campos de este formulario que Alpaca objetó;
  - `interno`: el rechazo lo corrige el equipo, no el usuario.

  Con `REJECTED`, `cuentaExternaId` puede venir `null`.
- **3FN.** Los campos van en `perfil_cuenta_broker_campo` (una fila por campo). El motivo y `interno` van en `perfil`.
- **Endpoint `GET/PUT /usuarios/me/datos-broker`.**
  - Solo mientras Alpaca no haya abierto la cuenta (`cuenta_broker_id` nulo); si no, 409.
  - El documento se muestra enmascarado y solo se cambia si se envía uno nuevo, que se vuelve a cifrar y debe ser único.
  - Aplica la misma validación del registro, incluida la edad.
- **E34 `DatosBrokerActualizados` `{ usuarioId }`,** sin datos personales, a `/critico`. ms05 vuelve a pedir los datos por la red interna. La cuenta queda `CORRECCION_ENVIADA` hasta el siguiente E15.

## Verificación

`./mvnw verify`: `javac -Xlint:all -Werror`, Checkstyle y PMD sin violaciones, **259 pruebas** y cobertura total del **95 %**.

Pruebas nuevas:

- `CorreccionDatosBrokerServicioTest` (7);
- 3 casos de E15 rechazado en `ProcesadorEventosTest`;
- 2 casos del endpoint en `UsuarioYAdminControladorTest`.
