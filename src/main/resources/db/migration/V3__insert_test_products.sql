INSERT INTO products
(category_id, name, slug, description, image_url)
VALUES
    (
        (SELECT id FROM categories WHERE slug = 'ai'),
        'ChatGPT Plus',
        'chatgpt-plus',
        'Подписка на AI-сервис ChatGPT Plus.',
        NULL
    ),
    (
        (SELECT id FROM categories WHERE slug = 'ai'),
        'Claude Pro',
        'claude-pro',
        'Подписка на AI-сервис Claude Pro.',
        NULL
    ),
    (
        (SELECT id FROM categories WHERE slug = 'software'),
        'Adobe Photoshop',
        'adobe-photoshop',
        'Программное обеспечение для обработки изображений.',
        NULL
    );

INSERT INTO product_variants
(product_id, name, price)
VALUES
    (
        (SELECT id FROM products WHERE slug = 'chatgpt-plus'),
        '1 месяц',
        990.00
    ),
    (
        (SELECT id FROM products WHERE slug = 'chatgpt-plus'),
        '12 месяцев',
        8990.00
    ),
    (
        (SELECT id FROM products WHERE slug = 'claude-pro'),
        '1 месяц',
        1190.00
    ),
    (
        (SELECT id FROM products WHERE slug = 'adobe-photoshop'),
        '1 месяц',
        1490.00
    );
