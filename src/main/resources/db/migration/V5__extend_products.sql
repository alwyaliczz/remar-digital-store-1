
-- Подробное форматированное описание
ALTER TABLE products
    ADD COLUMN description_content TEXT;

-- SEO-настройки
ALTER TABLE products
    ADD COLUMN seo_title VARCHAR(255);

ALTER TABLE products
    ADD COLUMN seo_description VARCHAR(500);

-- Статус публикации
ALTER TABLE products
    ADD COLUMN published BOOLEAN NOT NULL DEFAULT FALSE;

-- Дата последнего изменения
ALTER TABLE products
    ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
