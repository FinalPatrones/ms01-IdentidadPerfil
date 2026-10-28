-- ms01 · bd_identidad (db01). S3-04 y S3-05: datos que exige el bróker,
-- perfil con intereses y verificación del contacto antes de activar la cuenta.
-- Apunte: docs/apuntes/2026-10-26-datos-minimos-registro.md.

-- La cuenta nace sin verificar y pasa a ACTIVO al validar el código (HU-06 CA2).
INSERT INTO estado_usuario (codigo, descripcion) VALUES
    ('PENDIENTE_VERIFICACION', 'Registrado; falta validar el código enviado al teléfono');

-- Catálogos ----------------------------------------------------------------

CREATE TABLE tipo_documento (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO tipo_documento (codigo, descripcion) VALUES
    ('CC', 'Cédula de ciudadanía'),
    ('CE', 'Cédula de extranjería'),
    ('PASAPORTE', 'Pasaporte');

-- ms05 traduce estos códigos a los valores de funding_source de Alpaca.
CREATE TABLE origen_fondos (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO origen_fondos (codigo, descripcion) VALUES
    ('EMPLEO', 'Ingresos laborales'),
    ('AHORROS', 'Ahorros'),
    ('INVERSIONES', 'Rendimientos de inversiones'),
    ('HERENCIA', 'Herencia'),
    ('NEGOCIO', 'Ingresos de un negocio propio'),
    ('FAMILIA', 'Aportes familiares');

CREATE TABLE acuerdo (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO acuerdo (codigo, descripcion) VALUES
    ('CLIENTE_ALPACA', 'Acuerdo de cliente del bróker (Alpaca customer agreement)');

CREATE TABLE nivel_experiencia (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO nivel_experiencia (codigo, descripcion) VALUES
    ('PRINCIPIANTE', 'Primeras operaciones en bolsa'),
    ('INTERMEDIO', 'Opera con cierta frecuencia'),
    ('AVANZADO', 'Opera a diario o con órdenes condicionales');

-- Datos para el bróker (1:1 con el usuario) ----------------------------------
-- Nunca viajan en eventos ni van a los logs; ms05 los pide por
-- GET /interno/usuarios/{id}/datos-broker. Países en ISO 3166-1 alfa-3.

CREATE TABLE usuario_identificacion (
    usuario_id             UUID        PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    tipo_documento         VARCHAR(30) NOT NULL REFERENCES tipo_documento (codigo),
    numero_documento       VARCHAR(30) NOT NULL,
    fecha_nacimiento       DATE        NOT NULL,
    pais_ciudadania        VARCHAR(3)  NOT NULL,
    pais_nacimiento        VARCHAR(3)  NOT NULL,
    pais_residencia_fiscal VARCHAR(3)  NOT NULL,
    CONSTRAINT ck_identificacion_paises CHECK (
        pais_ciudadania ~ '^[A-Z]{3}$' AND pais_nacimiento ~ '^[A-Z]{3}$' AND pais_residencia_fiscal ~ '^[A-Z]{3}$')
);

-- Un documento abre una sola cuenta.
CREATE UNIQUE INDEX ux_identificacion_documento ON usuario_identificacion (tipo_documento, numero_documento);

CREATE TABLE usuario_direccion (
    usuario_id    UUID         PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    linea         VARCHAR(120) NOT NULL,
    ciudad        VARCHAR(80)  NOT NULL,
    departamento  VARCHAR(80)  NOT NULL,
    codigo_postal VARCHAR(12)  NOT NULL,
    pais          VARCHAR(3)   NOT NULL CHECK (pais ~ '^[A-Z]{3}$')
);

CREATE TABLE usuario_declaraciones (
    usuario_id             UUID    PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    persona_control        BOOLEAN NOT NULL,
    afiliado_bolsa_finra   BOOLEAN NOT NULL,
    politicamente_expuesto BOOLEAN NOT NULL,
    familiar_expuesto      BOOLEAN NOT NULL
);

CREATE TABLE usuario_origen_fondos (
    usuario_id    UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    origen_codigo VARCHAR(30) NOT NULL REFERENCES origen_fondos (codigo),
    PRIMARY KEY (usuario_id, origen_codigo)
);

-- Fecha e IP las pone el servidor (IP de X-Real-IP, que fija inf01).
CREATE TABLE aceptacion_acuerdo (
    id             UUID        PRIMARY KEY,
    usuario_id     UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    acuerdo_codigo VARCHAR(30) NOT NULL REFERENCES acuerdo (codigo),
    version        VARCHAR(40) NOT NULL,
    firmado_en     TIMESTAMPTZ NOT NULL,
    ip             VARCHAR(45) NOT NULL,
    CONSTRAINT ux_aceptacion UNIQUE (usuario_id, acuerdo_codigo, version)
);

-- Perfil e intereses ---------------------------------------------------------
-- mercado_codigo y sector_codigo son referencias lógicas a ms02 (sin FK física).

CREATE TABLE perfil (
    usuario_id           UUID        PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    nivel_codigo         VARCHAR(30) NOT NULL REFERENCES nivel_experiencia (codigo),
    premium_hasta        TIMESTAMPTZ,
    cuenta_broker_estado VARCHAR(30),
    actualizado_en       TIMESTAMPTZ NOT NULL
);

CREATE TABLE interes_mercado (
    usuario_id     UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    mercado_codigo VARCHAR(10) NOT NULL,
    PRIMARY KEY (usuario_id, mercado_codigo)
);

CREATE TABLE interes_sector (
    usuario_id    UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    sector_codigo VARCHAR(30) NOT NULL,
    PRIMARY KEY (usuario_id, sector_codigo)
);
