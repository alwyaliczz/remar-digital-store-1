-- ==========================================
-- ФАКТЫ О КОМПАНИИ
-- ==========================================

-- Проверяемые факты для страницы «О магазине» и разметки.
-- Оба поля необязательны: показываем только то, что
-- администратор подтвердил. Пустое значение скрывает
-- соответствующую строку на витрине.

ALTER TABLE site_settings
    ADD COLUMN since_year INT;

ALTER TABLE site_settings
    ADD COLUMN completed_orders INT;

ALTER TABLE site_settings
    ADD CONSTRAINT ck_site_settings_since_year
        CHECK (since_year IS NULL
            OR since_year BETWEEN 2000 AND 2100);

ALTER TABLE site_settings
    ADD CONSTRAINT ck_site_settings_completed_orders
        CHECK (completed_orders IS NULL
            OR completed_orders >= 0);
