package com.digitalstore.enums;

/**
 * Источник отзыва.
 */
public enum ReviewSource {

    // Оставлен покупателем через форму на сайте
    CUSTOMER("С сайта"),

    // Создан генератором в админке или при первичном заполнении
    GENERATED("Сгенерирован"),

    // Создан администратором вручную
    ADMIN("Вручную");

    private final String label;

    ReviewSource(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
