package com.digitalstore.entity;

/**
 * Тема вопроса в FAQ.
 *
 * <p>Группы задают порядок и якоря на странице {@code /faq}:
 * покупатель быстрее находит нужный ответ, а поисковые
 * системы видят логичную структуру вместо плоского списка.</p>
 */
public enum FaqGroup {

    ORDER("Оформление заказа", "order"),

    PAYMENT("Оплата", "payment"),

    DELIVERY("Получение товара", "delivery"),

    ACTIVATION("Ключи и активация", "activation"),

    GUARANTEE("Возврат и гарантия", "guarantee"),

    OTHER("Другое", "other");

    private final String label;
    private final String anchor;

    FaqGroup(String label, String anchor) {
        this.label = label;
        this.anchor = anchor;
    }

    public String getLabel() {
        return label;
    }

    public String getAnchor() {
        return anchor;
    }
}
