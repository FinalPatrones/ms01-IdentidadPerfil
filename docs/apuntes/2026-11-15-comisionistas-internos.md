# 2026-11-15 · Catálogo interno de comisionistas para ms12

**Qué:** `GET /interno/comisionistas` y `GET /interno/comisionistas/{id}` (solo red backend) devuelven los comisionistas activos o restringidos con certificación vigente: id, nombre, apellido, estado, certificación y fecha de alta. Los consume ms12 (escenario 6) para armar el catálogo que ve el inversionista.

**Por qué:** ms12 no debe leer db de ms01; el perfil público (titular, biografía, estilo…) vive en ms12, y la identidad y la certificación en ms01.

**Cómo se verificó:** `ComisionistasServicioTest` (filtra certificaciones vencidas y roles distintos) y `AuthControladorTest` (404 con `UsuarioNoEncontradoException`). `make calidad`: 273 pruebas, BUILD SUCCESS.
