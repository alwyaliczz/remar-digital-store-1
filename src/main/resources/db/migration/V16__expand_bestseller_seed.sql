-- ==========================================
-- РАСШИРЕНИЕ СТАРТОВОЙ ПОДБОРКИ «ХИТ ПРОДАЖ»
-- ==========================================

-- В каталоге на момент запуска опубликованы четыре подписки
-- и товары Albion Online. Дополняем подборку до восьми позиций,
-- чтобы на десктопе работала прокрутка по четыре карточки.
--
-- Если товара с таким slug нет, строка просто ничего не изменит.
UPDATE products p
SET bestseller = TRUE,
    bestseller_order = seed.position
FROM (VALUES
    ('albion-online-zoloto-albion-onlayn-zoloto-19000-zolota', 6),
    ('albion-online-zoloto-albion-onlayn-zoloto-9000-zolota', 7),
    ('albion-online-zoloto-albion-onlayn-zoloto-3500-zolota', 8)
) AS seed(slug, position)
WHERE p.slug = seed.slug;
