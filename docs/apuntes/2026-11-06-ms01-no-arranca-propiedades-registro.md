# 2026-11-06 · ms01 no arrancaba tras el PR de Habeas Data (#6)

**Síntoma:** `APPLICATION FAILED TO START — Parameter 8 of constructor in AutenticacionServicio
required a bean of type 'PropiedadesRegistro' that could not be found.`

**Causa:** al agregar `versionHabeasDatos` y reformatear `PropiedadesRegistro`, se borró
`@ConfigurationProperties("ms01.registro")` (y su import). `@ConfigurationPropertiesScan` solo
registra los records con esa anotación, así que el bean dejó de existir. Las pruebas no lo vieron:
son unitarias con Mockito y construyen el record a mano, sin levantar Spring.

**Corrección:** se restauró la anotación y se agregó `PropiedadesRegistroTest`, que crea el bean con
Spring (`ApplicationContextRunner`) desde `ms01.registro.*`. Sin la anotación falla con
"No ConfigurationProperties annotation found"; con ella pasa. `./mvnw verify` en verde.
