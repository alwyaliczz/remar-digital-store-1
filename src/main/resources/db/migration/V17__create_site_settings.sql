-- ==========================================
-- НАСТРОЙКИ САЙТА
-- ==========================================

-- Одна строка на весь сайт: рабочие аккаунты компании
-- в мессенджерах. Меняются в админке: /admin/settings
--
-- Ссылки необязательны. Если ссылка пустая,
-- соответствующая кнопка на странице оплаченного
-- заказа не показывается.

CREATE TABLE site_settings (
    id INTEGER PRIMARY KEY,

    -- Чат с менеджером в Telegram: https://t.me/<username>
    telegram_url VARCHAR(255),

    -- Чат с менеджером в MAX: https://max.ru/<username>
    max_url VARCHAR(255),

    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_site_settings_single_row
        CHECK (id = 1)
);

-- Строка создаётся один раз: дальше админка её обновляет.
INSERT INTO site_settings (id)
VALUES (1);
