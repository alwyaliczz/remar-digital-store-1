
package com.digitalstore.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/**
 * Строка списка товаров в административной панели.
 *
 * <p>Отдельный DTO нужен, чтобы список товаров отдавался одним
 * запросом вместе с категорией и статистикой тарифов, без
 * ленивых загрузок и N+1 запросов.</p>
 */
@Getter
@AllArgsConstructor
public class AdminProductListItem {

    private final Long id;

    private final String name;

    private final String slug;

    private final Boolean published;

    private final String imageUrl;

    private final String categoryName;

    // Количество всех тарифов товара
    private final int variantsTotal;

    // Количество активных тарифов товара
    private final int variantsActive;

    // Минимальная цена среди активных тарифов
    private final BigDecimal minActivePrice;

    // Товар входит в ручную подборку «Хит продаж»
    private final boolean bestseller;

    // Порядок вывода в подборке «Хит продаж»
    private final int bestsellerOrder;
}
