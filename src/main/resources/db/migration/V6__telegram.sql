-- Canal de notificación por Telegram (ext08). Un bot no puede escribirle a un
-- teléfono: el chat se obtiene cuando el usuario vincula su cuenta con el enlace
-- de un solo uso. Una cuenta de Telegram solo se vincula a un usuario.

INSERT INTO canal_notificacion (codigo, descripcion) VALUES ('TELEGRAM', 'Telegram');

CREATE TABLE usuario_telegram (
    usuario_id   UUID        PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    chat_id      VARCHAR(20) NOT NULL UNIQUE,
    vinculado_en TIMESTAMPTZ NOT NULL
);
