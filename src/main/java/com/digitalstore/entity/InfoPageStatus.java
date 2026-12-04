package com.digitalstore.entity;

/**
 * Статус информационной страницы.
 *
 * <p>Черновик не отдаётся покупателю: маршрут отвечает
 * {@code 404}, а страница не попадает в карту сайта и
 * {@code llms.txt}. Поэтому недописанный текст нельзя
 * случайно открыть по прямой ссылке из поиска.</p>
 */
public enum InfoPageStatus {

    DRAFT("Черновик"),

    PUBLISHED("Опубликована");

    private final String label;

    InfoPageStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
