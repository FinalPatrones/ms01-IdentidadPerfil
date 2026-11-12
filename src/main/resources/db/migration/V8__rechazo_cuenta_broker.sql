-- Rechazo de la cuenta en Alpaca (CuentaBrokerCreada con estado REJECTED, 12-nov):
-- motivo y campos que el usuario debe corregir en "Mis datos del bróker".
-- `interno` = el rechazo no depende del usuario (lo corrige el equipo).
-- Los campos van en su propia tabla (3FN): uno por fila.

ALTER TABLE perfil
    ADD COLUMN cuenta_broker_motivo  VARCHAR(500),
    ADD COLUMN cuenta_broker_interno BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE perfil_cuenta_broker_campo (
    usuario_id UUID        NOT NULL REFERENCES perfil (usuario_id) ON DELETE CASCADE,
    campo      VARCHAR(40) NOT NULL,
    PRIMARY KEY (usuario_id, campo)
);
