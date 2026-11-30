
-- ==========================================
-- REMAR: УДАЛЕНИЕ ДЕМОНСТРАЦИОННОГО КАТАЛОГА
-- ==========================================

-- В каталоге остаются только товары, импортированные
-- из выгрузки Маркета. Демо-карточки из первых
-- миграций больше не нужны.
--
-- Заказы ссылаются на тарифы (orders.product_variant_id),
-- поэтому сначала удаляются тестовые заказы на демо-товары
-- и их задания для CRM, затем сами товары. Галерея
-- и тарифы удаляются каскадом.

DELETE FROM crm_outbox
WHERE order_id IN (
    SELECT o.id
    FROM orders o
    JOIN product_variants v ON v.id = o.product_variant_id
    JOIN products p ON p.id = v.product_id
    WHERE p.slug IN (
        'seedance-dreamina',
        'claude-pro',
        'adobe-photoshop',
        'test-remar',
        'chai-ai-ruby-diamond',
        'ai-dungeon',
        'coddy-tech',
        'pdf2go-basic-standard'
    )
);

DELETE FROM orders
WHERE product_variant_id IN (
    SELECT v.id
    FROM product_variants v
    JOIN products p ON p.id = v.product_id
    WHERE p.slug IN (
        'seedance-dreamina',
        'claude-pro',
        'adobe-photoshop',
        'test-remar',
        'chai-ai-ruby-diamond',
        'ai-dungeon',
        'coddy-tech',
        'pdf2go-basic-standard'
    )
);

DELETE FROM products
WHERE slug IN (
    'seedance-dreamina',
    'claude-pro',
    'adobe-photoshop',
    'test-remar',
    'chai-ai-ruby-diamond',
    'ai-dungeon',
    'coddy-tech',
    'pdf2go-basic-standard'
);
