-- ==========================================
-- УПРАВЛЕНИЕ ОТЗЫВАМИ
-- ==========================================

-- Черновики не показываются на витрине, пока администратор
-- не проверит текст и не опубликует отзыв.
ALTER TABLE product_reviews
    ADD COLUMN published BOOLEAN NOT NULL DEFAULT TRUE;

-- Откуда пришёл отзыв: с сайта, из генератора или создан вручную.
ALTER TABLE product_reviews
    ADD COLUMN source VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER';

-- Ключ только для автоматически созданных отзывов. Защищает
-- от дублей, если приложение запустится в нескольких экземплярах.
ALTER TABLE product_reviews
    ADD COLUMN seed_key VARCHAR(100);

ALTER TABLE product_reviews
    ADD CONSTRAINT ck_product_reviews_source
        CHECK (source IN ('CUSTOMER', 'GENERATED', 'ADMIN'));

CREATE UNIQUE INDEX uq_product_reviews_seed_key
    ON product_reviews(seed_key)
    WHERE seed_key IS NOT NULL;

CREATE INDEX idx_product_reviews_published
    ON product_reviews(product_id, published, created_at DESC);

-- Отметка о том, что для товара уже выполнялась первичная
-- генерация. Если администратор удалит все отзывы, они не
-- появятся снова после перезапуска.
ALTER TABLE products
    ADD COLUMN reviews_seeded_at TIMESTAMP;
