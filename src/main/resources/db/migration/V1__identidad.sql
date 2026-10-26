-- ms01 · bd_identidad (db01). Modelo de identidad en 3FN (S3-04).
-- Intereses y preferencias llegan en migraciones posteriores.

CREATE TABLE estado_usuario (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO estado_usuario (codigo, descripcion) VALUES
    ('ACTIVO', 'Puede operar normalmente'),
    ('OPERACIONES_RESTRINGIDAS', 'Bloqueado por cumplimiento: puede consultar, no operar');

CREATE TABLE rol (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO rol (codigo, descripcion) VALUES
    ('INVERSIONISTA', 'Compra y vende acciones con su cuenta'),
    ('COMISIONISTA', 'Opera por cuenta de inversionistas asociados'),
    ('ADMINISTRADOR', 'Administra usuarios, roles y la plataforma'),
    ('OFICIAL_CUMPLIMIENTO', 'Revisa auditoría y restringe operaciones'),
    ('JUNTA_DIRECTIVA', 'Consulta reportes consolidados');

CREATE TABLE usuario (
    id              UUID         PRIMARY KEY,
    correo          VARCHAR(254) NOT NULL,
    nombre          VARCHAR(80)  NOT NULL,
    apellido        VARCHAR(80)  NOT NULL,
    telefono        VARCHAR(16)  NOT NULL,
    hash_contrasena VARCHAR(100) NOT NULL,
    estado          VARCHAR(30)  NOT NULL REFERENCES estado_usuario (codigo),
    creado_en       TIMESTAMPTZ  NOT NULL,
    actualizado_en  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_usuario_telefono_e164 CHECK (telefono ~ '^\+[1-9][0-9]{7,14}$')
);

-- El correo se compara sin distinguir mayúsculas.
CREATE UNIQUE INDEX ux_usuario_correo ON usuario (lower(correo));

CREATE TABLE usuario_rol (
    usuario_id UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    rol_codigo VARCHAR(30) NOT NULL REFERENCES rol (codigo),
    PRIMARY KEY (usuario_id, rol_codigo)
);

-- Outbox transaccional: el evento se guarda en la misma transacción que el
-- cambio y un publicador aparte lo envía a inf02 (/critico).
CREATE TABLE outbox (
    id            UUID         PRIMARY KEY,
    agregado_tipo VARCHAR(60)  NOT NULL,
    agregado_id   UUID         NOT NULL,
    tipo_evento   VARCHAR(80)  NOT NULL,
    payload       JSONB        NOT NULL,
    creado_en     TIMESTAMPTZ  NOT NULL,
    publicado_en  TIMESTAMPTZ
);

CREATE INDEX ix_outbox_pendientes ON outbox (creado_en) WHERE publicado_en IS NULL;
