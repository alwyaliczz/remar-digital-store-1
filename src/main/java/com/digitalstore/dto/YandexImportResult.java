
package com.digitalstore.dto;

import lombok.Getter;

import java.io.Serializable;

/**
 * Результат импорта одной карточки из Яндекс.Маркета.
 */
@Getter
public class YandexImportResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String name;

    /**
     * Категория каталога, в которую попал товар.
     */
    private final String categoryName;

    private final String status;

    private final Long productId;

    private final int imageCount;

    private final String message;

    /**
     * Сколько тарифов собрано для карточки.
     */
    private final int variantCount;

    /**
     * Сколько тарифов добавлено к уже существующей карточке.
     */
    private final int addedVariantCount;

    public YandexImportResult(
            String name,
            String categoryName,
            String status,
            Long productId,
            int imageCount,
            String message,
            int variantCount,
            int addedVariantCount
    ) {
        this.name = name;
        this.categoryName = categoryName;
        this.status = status;
        this.productId = productId;
        this.imageCount = imageCount;
        this.message = message;
        this.variantCount = variantCount;
        this.addedVariantCount = addedVariantCount;
    }

    public String getStatusLabel() {

        return switch (status) {
            case "created" -> "Добавлен";
            case "updated" -> "Дополнен";
            case "skipped" -> "Пропущен";
            default -> "Ошибка";
        };
    }

    public String getStatusClass() {

        return switch (status) {
            case "created", "updated" -> "status-active";
            case "skipped" -> "status-draft";
            default -> "status-inactive";
        };
    }

    public boolean isCreated() {
        return "created".equals(status);
    }
}
