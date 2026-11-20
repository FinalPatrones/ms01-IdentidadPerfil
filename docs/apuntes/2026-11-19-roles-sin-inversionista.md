# Usuarios sin rol inversionista

19-nov-2026 · rama `feat/ms01/administracion/roles-sin-inversionista`

## Por qué

En la revisión del frontend del 18-nov se pidió que no todos los usuarios tengan que ser inversionistas: deben tener al menos un rol, pero no necesariamente ese. `validarCambioDeRoles` rechazaba cualquier cambio de INVERSIONISTA ("nace con el registro").

## Decisión

- **Quitar** INVERSIONISTA: permitido, siempre que quede al menos un rol. El perfil bursátil, el portafolio y la cuenta en el custodio se conservan; solo deja de verse la interfaz de inversionista (el token ya no trae el rol).
- **Asignar** INVERSIONISTA: solo a quien tiene perfil de inversionista (`perfil` existe, es decir, se registró como inversionista y tiene cuenta en el custodio). A un usuario interno creado por el administrador no se le puede dar, porque no tiene datos para el bróker.
- Las demás reglas no cambian (certificación del comisionista, último administrador, uno mismo).

## Verificación

`./mvnw verify` (javac `-Xlint:all -Werror`, Checkstyle, PMD y pruebas). `AdministracionServicioTest.elRolInversionistaSePuedeQuitarYSoloVuelveAQuienTienePerfil`.
