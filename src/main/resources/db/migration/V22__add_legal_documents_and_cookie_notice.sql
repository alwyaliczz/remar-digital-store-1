-- ==========================================
-- ДОКУМЕНТЫ МАГАЗИНА
-- ==========================================

-- Раздел «Документы»: политика обработки данных
-- и пользовательское соглашение. Адреса страниц:
--   LEGAL -> /legal/<slug>
-- У раздела нет списка материалов: документы
-- показываются ссылками в подвале сайта и правятся
-- в админке (/admin/content/pages).

ALTER TABLE info_pages
    DROP CONSTRAINT ck_info_pages_section;

ALTER TABLE info_pages
    ADD CONSTRAINT ck_info_pages_section
        CHECK (section IN ('HELP', 'ARTICLE', 'ABOUT', 'LEGAL'));

-- ==========================================
-- УВЕДОМЛЕНИЕ ОБ ИСПОЛЬЗОВАНИИ COOKIE
-- ==========================================

-- Плашка появляется при первом посещении и скрывается
-- после нажатия «Понятно». Текст правится в админке
-- (/admin/settings). Токен {policy} заменяется ссылкой
-- на политику обработки данных.

ALTER TABLE site_settings
    ADD COLUMN cookie_notice_enabled BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE site_settings
    ADD COLUMN cookie_notice_text VARCHAR(600);

UPDATE site_settings
SET cookie_notice_text =
        'Сайт использует cookie и сервисы веб-аналитики '
        || '(Яндекс Метрика, VK Реклама), чтобы заказ '
        || 'оформлялся без ошибок, а статистика посещений '
        || 'считалась корректно. Подробнее — в разделе '
        || '{policy}.'
WHERE cookie_notice_text IS NULL;
