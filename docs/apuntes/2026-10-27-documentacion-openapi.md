# 27-oct-2026 · Documentación OpenAPI (Swagger) de ms01

Rama: `feat/ms01/registro/datos-broker-y-verificacion`. Va en la misma rama que el registro porque esos cambios aún no tienen commit y no se pueden separar. Si se prefiere un PR aparte, hay que hacer commit del registro primero y mover estos archivos a `feat/ms01/documentacion/openapi`. Convención nueva: `repositorios/CLAUDE.md` §10 (ms01 es la referencia).

## Decisiones

- **springdoc-openapi 3.1.1** (`springdoc-openapi-starter-webmvc-ui`), compilado contra Spring Boot 4.1.0. La 3.2.0 (24 oct) pide Boot 4.1.2 y es demasiado reciente.
- **Rutas:**
  - especificación en `/docs/openapi.json`;
  - Swagger UI en `/docs/swagger-ui/index.html`, con `/docs` y `/docs/` redirigiendo a ella;
  - sin JWT.

  `/v3/api-docs` y `/swagger-ui/**` quedan cerradas (401).
- **`server.forward-headers-strategy=framework`:** detrás de inf01 la UI se publica como `/ms01/docs/` (`X-Forwarded-Prefix: /ms01`) y arma sus enlaces con ese prefijo. Efecto adicional: Spring también aplica `X-Forwarded-Proto`, `Host` y `Port` de inf01. ms01 solo es alcanzable por la red backend, así que esas cabeceras son confiables.
- **Contenido (`OpenApiConfig` y anotaciones):**
  - servidores `/api` (inf01) y `/` (directo);
  - esquema `jwt` (bearer) en `/auth/verificar`;
  - grupos Registro, Autenticación e "Interno (red backend)";
  - códigos de error de cada operación;
  - ejemplo ficticio del cuerpo del registro;
  - valores permitidos de los catálogos y formato ISO alfa-3 de los países.

  Las validaciones de Bean Validation (`@Pattern`, `@Size`, `required`) salen solas en los esquemas.
- **Visibilidad:** la decide inf01/inf05. Solo por la IP pública, nunca por el dominio, y se oculta con `DOCS_OCULTAR_EN_IP=true` en Infisical `/compartidos`. ms01 no lee esa variable: en la red backend la documentación siempre está.

## Verificación

- `./mvnw verify`: BUILD SUCCESS.
  - 90 pruebas, con `OpenApiConfigTest` y dos casos web: `/docs` sin token y rutas por defecto cerradas;
  - 0 violaciones;
  - cobertura de líneas 96,5 %.
- Postman: 34 peticiones, 37 aserciones, 0 fallos. Incluye la spec, con las rutas del registro, el login y el interno, y la UI.
- La spec generada tiene las 8 operaciones con sus códigos, `RespuestaRegistro` como cuerpo del 201 y el ejemplo del registro. Probada detrás de un Nginx con el snippet de inf04: la UI pide `/ms01/docs/openapi.json/swagger-config` y la redirección conserva prefijo y puerto.
