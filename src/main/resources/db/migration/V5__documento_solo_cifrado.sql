-- ms01 · bd_identidad (db01). Después de V4 (cifrado de las filas existentes) el
-- número de documento solo queda cifrado.

ALTER TABLE usuario_identificacion
    ALTER COLUMN numero_documento_cifrado SET NOT NULL,
    ALTER COLUMN huella_documento SET NOT NULL,
    DROP COLUMN numero_documento;
