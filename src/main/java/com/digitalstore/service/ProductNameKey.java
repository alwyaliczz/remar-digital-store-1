
package com.digitalstore.service;

import java.util.Locale;

/**
 * Ключ сравнения названий товаров и тарифов.
 *
 * <p>Регистр, «ё», лишние пробелы и пунктуация ничего не значат
 * при сравнении названий, поэтому и название карточки, и название
 * тарифа приводятся к одному ключу: строчные буквы, «ё» → «е»,
 * всё, кроме букв и цифр, заменено пробелом.</p>
 */
public final class ProductNameKey {

    private ProductNameKey() {
    }

    /**
     * Нормализованный ключ названия.
     * Для {@code null} возвращается пустая строка.
     */
    public static String of(String value) {

        if (value == null) {
            return "";
        }

        String lower = value.toLowerCase(Locale.ROOT)
                .replace('ё', 'е');

        StringBuilder result = new StringBuilder(lower.length());

        boolean space = false;

        for (char symbol : lower.toCharArray()) {

            if (Character.isLetterOrDigit(symbol)) {

                result.append(symbol);
                space = false;

            } else if (!space && !result.isEmpty()) {

                result.append(' ');
                space = true;
            }
        }

        return result.toString().trim();
    }
}
