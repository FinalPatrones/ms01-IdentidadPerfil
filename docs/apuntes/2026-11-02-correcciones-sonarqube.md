# 2026-11-02 · Correcciones pedidas por SonarQube

**Rama:** `feat/ms01/identidad/sesion-perfil-administracion-eventos`.

## Qué pasó

El *quality gate* de SonarQube rechazó la rama y por eso no se desplegó. Encontró tres hallazgos:

| Severidad | Archivo | Regla | Corrección |
|---|---|---|---|
| Blocker | `V3__sesion_preferencias_administracion.sql` L21 | `UPDATE` sin `WHERE` | `UPDATE usuario SET estado_cambiado_en = actualizado_en WHERE estado_cambiado_en IS NULL;` |
| High | `AdministradorInicial.java` L75 | Guardar y reusar el `Random` | `new SecureRandom()` por llamada → constante `private static final SecureRandom ALEATORIO`, igual que el campo `aleatorio` de `CodigosMfa`, `SesionServicio` y `AdministracionServicio`. |
| Medium | `AlmacenesConfig.java` L19 | `@Qualifier` redundante en un `@Bean` | `@Bean` + `@Qualifier(RECUPERACION)` → `@Bean(RECUPERACION)`. El bean se llama `recuperacion` y `@Qualifier(AlmacenesConfig.RECUPERACION)` lo sigue resolviendo por nombre en `ContrasenaServicio`. `RedisAlmacenMfa` sigue como `@Primary` para el MFA. |

## Por qué no cambia el comportamiento

- **V3:** justo antes, `ADD COLUMN estado_cambiado_en` deja la columna en `NULL` en todas las filas, así que el `WHERE` selecciona las mismas filas. Solo hace explícita la intención: rellenar lo que está vacío antes del `SET NOT NULL`.
- **Editar V3 es seguro** porque solo existe en esta rama (commit `0f1093f`): todavía no llegó a `main` y Flyway no la aplicó en la VPS. Si alguien la corrió en una base local, Flyway va a rechazar el checksum: hay que recrear la base local o correr `flyway repair`.

## Verificación

`make calidad`: javac `-Werror`, Checkstyle y PMD sin hallazgos; 198 pruebas, 0 fallos. Falta el nuevo análisis de SonarQube cuando se haga push.
