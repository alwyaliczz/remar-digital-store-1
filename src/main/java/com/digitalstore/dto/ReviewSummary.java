
package com.digitalstore.dto;

import com.digitalstore.util.RelativeDateFormatter;

import java.util.Locale;

/**
 * Сводка отзывов товара: количество и сумма оценок.
 *
 * <p>Сумма хранится вместо среднего, чтобы можно было одним
 * запросом собрать статистику по всему каталогу. Учитываются
 * только опубликованные отзывы.</p>
 */
public record ReviewSummary(long count, long ratingSum) {

    public static final ReviewSummary EMPTY =
            new ReviewSummary(0, 0);

    public long getCount() {
        return count;
    }

    public long getRatingSum() {
        return ratingSum;
    }

    public double getAverage() {

        return count == 0
                ? 0
                : (double) ratingSum / count;
    }

    /**
     * Средняя оценка для интерфейса: «4,9».
     */
    public String getAverageLabel() {

        if (count == 0) {
            return "—";
        }

        return String.format(
                Locale.US,
                "%.1f",
                getAverage()
        ).replace('.', ',');
    }

    /**
     * Средняя оценка, округлённая до целых звёзд.
     */
    public long getAverageRounded() {

        return count == 0
                ? 0
                : Math.round(getAverage());
    }

    /**
     * Подпись количества: «12 отзывов».
     */
    public String getCountLabel() {

        if (count == 0) {
            return "пока нет отзывов";
        }

        return count + " "
                + RelativeDateFormatter.plural(
                        count,
                        "отзыв",
                        "отзыва",
                        "отзывов"
                );
    }
}
