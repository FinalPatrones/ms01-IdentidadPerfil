-- S6-36 · CU-34 · RF-57 · HU-08 CA3 (backlog) / HU-05 CA3 (especificación).
-- NULL significa que aún no se ha enviado una edición; no supone sincronización previa.
ALTER TABLE usuario
    ADD COLUMN version_datos INTEGER NOT NULL DEFAULT 0 CHECK (version_datos >= 0),
    ADD COLUMN sincronizacion_broker_estado VARCHAR(20),
    ADD COLUMN sincronizacion_broker_motivo VARCHAR(300),
    ADD COLUMN sincronizacion_broker_fecha TIMESTAMPTZ,
    ADD CONSTRAINT ck_usuario_sincronizacion_broker CHECK (
        (version_datos = 0 AND sincronizacion_broker_estado IS NULL
            AND sincronizacion_broker_motivo IS NULL AND sincronizacion_broker_fecha IS NULL)
        OR (version_datos > 0 AND sincronizacion_broker_estado IS NOT NULL
            AND sincronizacion_broker_estado IN ('PENDIENTE', 'SINCRONIZADO', 'RECHAZADO')
            AND sincronizacion_broker_fecha IS NOT NULL
            AND ((sincronizacion_broker_estado = 'RECHAZADO' AND sincronizacion_broker_motivo IS NOT NULL)
                OR (sincronizacion_broker_estado <> 'RECHAZADO' AND sincronizacion_broker_motivo IS NULL))));

-- Valores de los campos modificados antes/después. El número de documento siempre AES-GCM,
-- también en las instantáneas históricas. No incluye credenciales ni preferencias.
CREATE TABLE historial_identificacion (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    version_datos INTEGER NOT NULL CHECK (version_datos > 0),
    origen VARCHAR(30) NOT NULL CHECK (origen IN ('EDICION_PERFIL', 'CORRECCION_RECHAZO')),
    ocurrido_en TIMESTAMPTZ NOT NULL,
    anteriores JSONB NOT NULL,
    nuevos JSONB NOT NULL,
    CONSTRAINT ux_historial_identificacion_version UNIQUE (usuario_id, version_datos)
);
