
-- Сохраняем названия товара и тарифа
-- на момент оформления заказа

ALTER TABLE orders
    ADD COLUMN product_name VARCHAR(255),
    ADD COLUMN variant_name VARCHAR(100);

-- Заполняем существующие заказы
-- актуальными названиями товаров и тарифов

UPDATE orders o
SET
    product_name = p.name,
    variant_name = v.name
FROM product_variants v
         JOIN products p ON p.id = v.product_id
WHERE o.product_variant_id = v.id;

-- Для новых заказов эти поля обязательны

ALTER TABLE orders
    ALTER COLUMN product_name SET NOT NULL,
    ALTER COLUMN variant_name SET NOT NULL;
