-- Usuarios de prueba sin verificación en dos pasos (14-nov). El administrador la apaga
-- desde la administración de usuarios: el login entrega la sesión sin código, los
-- depósitos y retiros no piden código y una cuenta pendiente de verificación se activa.
-- Al volver a exigirla se cierran sus sesiones y el siguiente login pide el código.

ALTER TABLE usuario
    ADD COLUMN mfa_exento BOOLEAN NOT NULL DEFAULT FALSE;
