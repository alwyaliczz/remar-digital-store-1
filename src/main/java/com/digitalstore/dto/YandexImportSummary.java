
package com.digitalstore.dto;

import lombok.Getter;

import java.io.Serializable;
import java.util.List;

/**
 * Итоги импорта выгрузки Яндекс.Маркета.
 */
@Getter
public class YandexImportSummary implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String categoryName;

    /**
     * Распределялись ли товары по категориям автоматически.
     */
    private final boolean autoCategory;

    /**
     * Собирались ли строки одинаковых товаров
     * в одну карточку с тарифами.
     */
    private final boolean groupTariffs;

    private final int requested;

    /**
     * Сколько новых карточек создано.
     */
    private final int createdCount;

    /**
     * Сколько существующих карточек дополнено тарифами.
     */
    private final int updatedCount;

    /**
     * Сколько карточек уже было в каталоге и осталось
     * без изменений.
     */
    private final int skippedCount;

    private final int failedCount;

    private final List<YandexImportResult> results;

    public YandexImportSummary(
            String categoryName,
            boolean autoCategory,
            boolean groupTariffs,
            int requested,
            int createdCount,
            int updatedCount,
            int skippedCount,
            int failedCount,
            List<YandexImportResult> results
    ) {
        this.categoryName = categoryName;
        this.autoCategory = autoCategory;
        this.groupTariffs = groupTariffs;
        this.requested = requested;
        this.createdCount = createdCount;
        this.updatedCount = updatedCount;
        this.skippedCount = skippedCount;
        this.failedCount = failedCount;
        this.results = results;
    }

    /**
     * Подпись категории для страницы результатов.
     */
    public String getCategoryLabel() {

        return autoCategory
                ? "автоматически по типу товара"
                : categoryName;
    }

    /**
     * Подпись режима склейки одинаковых товаров.
     */
    public String getGroupingLabel() {

        return groupTariffs
                ? "одинаковые товары собраны в карточки с тарифами"
                : "каждая строка выгрузки — отдельная карточка";
    }
}
