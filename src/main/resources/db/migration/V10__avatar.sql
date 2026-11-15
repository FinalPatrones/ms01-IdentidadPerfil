-- Avatar de perfil (AUD-232, HU-13 CA4-CA6). Protocolo:
-- ProyectoFinal/docs/apuntes/2026-11-14-foto-perfil-avatar.md
-- Una fila por usuario: color propio derivado del UUID (paleta v1) y, si subió foto, el blob
-- vigente en db21 (contenedor avatares). El avatar predeterminado (SVG) se sube después del
-- commit; subido_a_blob = false lo deja pendiente para el reconciliador.
CREATE TABLE usuario_avatar (
    usuario_id     UUID PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    color          VARCHAR(7)  NOT NULL CHECK (color ~ '^#[0-9A-F]{6}$'),
    paleta         SMALLINT    NOT NULL DEFAULT 1,
    tipo           VARCHAR(14) NOT NULL DEFAULT 'PREDETERMINADO'
                   CHECK (tipo IN ('PREDETERMINADO', 'FOTO')),
    version_foto   INT         NOT NULL DEFAULT 0 CHECK (version_foto >= 0),
    blob_vigente   VARCHAR(120),
    sha256         VARCHAR(64),
    subido_a_blob  BOOLEAN     NOT NULL DEFAULT FALSE,
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_usuario_avatar_foto CHECK ((tipo = 'FOTO') = (blob_vigente IS NOT NULL))
);

CREATE INDEX ix_usuario_avatar_pendiente ON usuario_avatar (usuario_id) WHERE NOT subido_a_blob;

-- Usuarios existentes: mismo algoritmo que PaletaAvatar.color (Java) y core/avatar.ts (frontend).
INSERT INTO usuario_avatar (usuario_id, color)
SELECT id,
       (ARRAY['#A3484B', '#A04E2B', '#975800', '#866300', '#6E6E00', '#4D7726', '#187C49', '#007E68',
              '#007C84', '#00769A', '#196EA9', '#4A64AE', '#695BA9', '#80529A', '#924B84', '#9E4869'])
       [get_byte(sha256(convert_to(id::text, 'UTF8')), 0) % 16 + 1]
FROM usuario;
