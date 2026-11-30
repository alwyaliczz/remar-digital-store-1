-- ==========================================
-- ХИТЫ ПРОДАЖ
-- ==========================================

-- Отметка «Хит продаж» и порядок вывода в подборке.
-- Порядок задаётся вручную в карточке товара.
ALTER TABLE products
    ADD COLUMN bestseller BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE products
    ADD COLUMN bestseller_order INTEGER NOT NULL DEFAULT 10;

ALTER TABLE products
    ADD CONSTRAINT ck_products_bestseller_order
        CHECK (bestseller_order BETWEEN 1 AND 999);

-- Частичный индекс: выборка хитов не просматривает весь каталог.
CREATE INDEX idx_products_bestsellers
    ON products(bestseller_order, id)
    WHERE bestseller = TRUE;

-- Стартовая подборка. Если товара с таким slug нет,
-- соответствующая строка просто ничего не изменит.
UPDATE products p
SET bestseller = TRUE,
    bestseller_order = seed.position
FROM (VALUES
    ('imazing-klyuch-aktivacii', 1),
    ('podpiska-kling-ai', 2),
    ('popolnenie-podpiski-kling-ai', 3),
    ('podpiska-syntx-ai', 4),
    ('podpiska-deevid-ai', 5),
    ('podpiska-syntx-ai-eilte', 6),
    ('podpiska-syntx-ai-vip', 7),
    ('podpiska-syntx-ai-ultra-eilte', 8)
) AS seed(slug, position)
WHERE p.slug = seed.slug;
