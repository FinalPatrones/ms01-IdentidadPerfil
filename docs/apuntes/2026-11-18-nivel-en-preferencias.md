# Nivel bursátil en `PreferenciasActualizadas` (E02)

18-nov-2026 · rama `feat/ms01/perfil/nivel-en-preferencias`

## Por qué

El dashboard de la junta (escenario 9, ms10) debe separar los usuarios en principiantes y experimentados y contar sus transacciones por mercado. El nivel (`PRINCIPIANTE`, `INTERMEDIO`, `AVANZADO`) solo existía en ms01 y no viajaba en ningún evento.

## Qué cambió

- `PreferenciasActualizadas` (E02, `/soporte`) lleva `nivelExperiencia` (`null` para usuarios sin perfil bursátil).
- `PUT /usuarios/me` con un nivel nuevo (`PerfilServicio.cambiarNivel`) ahora publica E02; antes no publicaba nada.
- Contrato y descripción OpenAPI actualizados. El campo es aditivo: ms08 y ms09 lo ignoran.

## Verificación

`./mvnw verify` (compilación con `-Xlint:all -Werror`, Checkstyle, PMD y pruebas): sin errores. `PreferenciasYPerfilServicioTest` comprueba el nivel en el evento al cambiarlo.
