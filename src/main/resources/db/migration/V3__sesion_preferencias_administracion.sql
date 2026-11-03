-- ms01 · bd_identidad (db01). Sesión (refresh tokens y versión de sesión),
-- preferencias (HU-12, HU-14, HU-15), administración de usuarios internos
-- (S3-09 · HU-09), proyecciones de ms05/ms09/ms11, inbox y cifrado del documento.
-- Apunte: docs/apuntes/2026-11-02-sesion-perfil-administracion-eventos.md.

-- Estado y sesión del usuario ------------------------------------------------

-- Desactivado por un administrador: no inicia sesión ni refresca (HU-07 CA3, HU-09 CA1).
INSERT INTO estado_usuario (codigo, descripcion) VALUES
    ('INACTIVO', 'Desactivado por un administrador: no puede iniciar sesión');

-- version_sesion viaja en el claim "sv" del access token. Al revocar las sesiones
-- (logout global, cambio de contraseña, cambio de rol o de estado) sube en uno y
-- los tokens con una versión menor dejan de valer (jwt:deny:usuario:{id} en db05).
-- estado_cambiado_en descarta eventos de restricción que lleguen fuera de orden.
ALTER TABLE usuario
    ADD COLUMN version_sesion             INTEGER     NOT NULL DEFAULT 0,
    ADD COLUMN estado_cambiado_en         TIMESTAMPTZ,
    ADD COLUMN notificaciones_personalizadas BOOLEAN  NOT NULL DEFAULT FALSE;

UPDATE usuario SET estado_cambiado_en = actualizado_en WHERE estado_cambiado_en IS NULL;
ALTER TABLE usuario ALTER COLUMN estado_cambiado_en SET NOT NULL;

-- Refresh tokens rotativos: solo el SHA-256 del token. reemplazado_por encadena la
-- rotación; presentar uno ya rotado es reuso y revoca todas las sesiones del usuario.
CREATE TABLE refresh_token (
    id              UUID        PRIMARY KEY,
    usuario_id      UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    hash_token      VARCHAR(64) NOT NULL,
    emitido_en      TIMESTAMPTZ NOT NULL,
    expira_en       TIMESTAMPTZ NOT NULL,
    revocado_en     TIMESTAMPTZ,
    reemplazado_por UUID        REFERENCES refresh_token (id),
    CONSTRAINT ux_refresh_token_hash UNIQUE (hash_token),
    CONSTRAINT ck_refresh_token_hash CHECK (hash_token ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_token_vigencia CHECK (expira_en > emitido_en)
);

CREATE INDEX ix_refresh_token_activos ON refresh_token (usuario_id) WHERE revocado_en IS NULL;

-- Proyecciones de otros servicios en el perfil ----------------------------------

-- CuentaBrokerCreada (ms05) y SuscripcionActivada/Cancelada (ms11). Las fechas
-- *_actualizado_en guardan el ocurridoEn del último evento aplicado.
ALTER TABLE perfil
    ADD COLUMN cuenta_broker_id             VARCHAR(64),
    ADD COLUMN cuenta_broker_actualizado_en TIMESTAMPTZ,
    ADD COLUMN premium_actualizado_en       TIMESTAMPTZ,
    ADD CONSTRAINT ck_perfil_cuenta_broker_estado CHECK (
        cuenta_broker_estado IS NULL OR cuenta_broker_estado ~ '^[A-Z_]{2,30}$');

-- Preferencias de notificación (HU-12 · RF-18 · RF-26) --------------------------

CREATE TABLE canal_notificacion (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO canal_notificacion (codigo, descripcion) VALUES
    ('EMAIL', 'Correo electrónico'),
    ('SMS', 'Mensaje de texto'),
    ('WHATSAPP', 'WhatsApp');

CREATE TABLE evento_notificable (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO evento_notificable (codigo, descripcion) VALUES
    ('ORDEN_EJECUTADA', 'Una orden se ejecutó total o parcialmente'),
    ('ORDEN_RECHAZADA', 'Una orden fue rechazada'),
    ('ORDEN_CANCELADA', 'Una orden fue cancelada'),
    ('MERCADO_APERTURA', 'Apertura de un mercado de interés'),
    ('MERCADO_CIERRE', 'Cierre de un mercado de interés'),
    ('SALDO_ACTUALIZADO', 'Cambió el saldo disponible'),
    ('RESUMEN_DIARIO', 'Resumen diario del portafolio'),
    ('ALERTA_PRECIO', 'Se disparó una alerta de precio');

-- Qué evento llega por qué canal. Si usuario.notificaciones_personalizadas es falso,
-- rigen las predeterminadas (todos los eventos por EMAIL) y esta tabla está vacía.
CREATE TABLE preferencia_notificacion (
    usuario_id    UUID        NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    evento_codigo VARCHAR(30) NOT NULL REFERENCES evento_notificable (codigo),
    canal_codigo  VARCHAR(30) NOT NULL REFERENCES canal_notificacion (codigo),
    PRIMARY KEY (usuario_id, evento_codigo, canal_codigo)
);

-- Preferencias de visualización (HU-15) ------------------------------------------

CREATE TABLE tipo_vista (
    codigo      VARCHAR(20)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO tipo_vista (codigo, descripcion) VALUES
    ('GRAFICO', 'Gráfico de composición'),
    ('LISTA', 'Lista de posiciones');

CREATE TABLE orden_portafolio (
    codigo      VARCHAR(20)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO orden_portafolio (codigo, descripcion) VALUES
    ('PESO', 'Mayor peso en el portafolio primero'),
    ('NOMBRE', 'Alfabético por símbolo'),
    ('RENDIMIENTO', 'Mayor rendimiento primero'),
    ('VALOR', 'Mayor valor de mercado primero');

CREATE TABLE preferencia_visualizacion (
    usuario_id         UUID         PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    tipo_vista         VARCHAR(20)  NOT NULL REFERENCES tipo_vista (codigo),
    orden              VARCHAR(20)  NOT NULL REFERENCES orden_portafolio (codigo),
    ocultar_menor_peso BOOLEAN      NOT NULL,
    umbral_peso_pct    NUMERIC(5, 2),
    actualizado_en     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_visualizacion_umbral CHECK (
        (ocultar_menor_peso AND umbral_peso_pct BETWEEN 0.1 AND 50)
        OR (NOT ocultar_menor_peso AND umbral_peso_pct IS NULL))
);

-- Preferencias de operación (HU-14; las consulta ms04) ----------------------------

CREATE TABLE tipo_orden (
    codigo      VARCHAR(20)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);

INSERT INTO tipo_orden (codigo, descripcion) VALUES
    ('MERCADO', 'Al mejor precio disponible'),
    ('LIMITE', 'Con precio límite'),
    ('STOP', 'Se activa al alcanzar un precio'),
    ('STOP_LIMITE', 'Stop que se convierte en límite');

CREATE TABLE preferencia_operacion (
    usuario_id           UUID          PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    tipo_orden_defecto   VARCHAR(20)   NOT NULL REFERENCES tipo_orden (codigo),
    limite_diario_usd    NUMERIC(14, 2),
    doble_autorizacion   BOOLEAN       NOT NULL,
    umbral_doble_aut_usd NUMERIC(14, 2),
    actualizado_en       TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_operacion_limite CHECK (limite_diario_usd IS NULL OR limite_diario_usd > 0),
    CONSTRAINT ck_operacion_doble CHECK (
        (doble_autorizacion AND umbral_doble_aut_usd > 0)
        OR (NOT doble_autorizacion AND umbral_doble_aut_usd IS NULL))
);

-- Usuarios internos (S3-09 · HU-09 CA3) -------------------------------------------

-- Certificación del comisionista: obligatoria para tener el rol COMISIONISTA.
CREATE TABLE certificacion_comisionista (
    usuario_id      UUID         PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    numero          VARCHAR(40)  NOT NULL,
    entidad         VARCHAR(120) NOT NULL,
    vigente_hasta   DATE         NOT NULL,
    registrado_en   TIMESTAMPTZ  NOT NULL,
    registrado_por  UUID         NOT NULL REFERENCES usuario (id)
);

-- Inbox: idempotencia de los eventos consumidos de inf02 (/critico, cola ms01.eventos).
CREATE TABLE inbox (
    event_id     UUID         PRIMARY KEY,
    tipo_evento  VARCHAR(80)  NOT NULL,
    recibido_en  TIMESTAMPTZ  NOT NULL,
    procesado_en TIMESTAMPTZ
);

-- Cifrado del número de documento -------------------------------------------------
-- AES-256-GCM (numero_documento_cifrado, base64 de IV + texto cifrado) y una huella
-- HMAC-SHA256 para la unicidad (no se puede indexar un texto cifrado con IV
-- aleatorio). Las llaves se derivan de SECRET_APP. V4 (Java) cifra las filas que ya
-- existen y V5 borra la columna en claro.
ALTER TABLE usuario_identificacion
    ADD COLUMN numero_documento_cifrado VARCHAR(200),
    ADD COLUMN huella_documento         VARCHAR(64),
    ALTER COLUMN numero_documento DROP NOT NULL,
    ADD CONSTRAINT ck_identificacion_huella CHECK (huella_documento ~ '^[0-9a-f]{64}$');

DROP INDEX ux_identificacion_documento;
CREATE UNIQUE INDEX ux_identificacion_documento ON usuario_identificacion (tipo_documento, huella_documento);
