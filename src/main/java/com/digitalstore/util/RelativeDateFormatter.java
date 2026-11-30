
package com.digitalstore.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Подпись даты отзыва в стиле витрины:
 * «сегодня в 14:22», «вчера в 18:04», «28 ноября»,
 * «28 ноября 2025».
 */
public final class RelativeDateFormatter {

    private static final String[] MONTHS = {
            "января",
            "февраля",
            "марта",
            "апреля",
            "мая",
            "июня",
            "июля",
            "августа",
            "сентября",
            "октября",
            "ноября",
            "декабря"
    };

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm");

    private static final DateTimeFormatter FULL_DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private RelativeDateFormatter() {
    }

    public static String format(LocalDateTime dateTime) {
        return format(dateTime, LocalDateTime.now());
    }

    /**
     * Перегрузка с явным «сейчас» — для стабильных тестов.
     */
    static String format(LocalDateTime dateTime, LocalDateTime now) {

        if (dateTime == null) {
            return "";
        }

        LocalDate date = dateTime.toLocalDate();
        LocalDate today = now.toLocalDate();

        if (date.equals(today)) {
            return "сегодня в " + dateTime.format(TIME);
        }

        if (date.equals(today.minusDays(1))) {
            return "вчера в " + dateTime.format(TIME);
        }

        String label = date.getDayOfMonth()
                + " "
                + MONTHS[date.getMonthValue() - 1];

        if (date.getYear() != now.getYear()) {
            label += " " + date.getYear();
        }

        return label;
    }

    /**
     * Полная дата для атрибута title.
     */
    public static String formatFull(LocalDateTime dateTime) {

        return dateTime == null
                ? ""
                : dateTime.format(FULL_DATE_TIME);
    }

    /**
     * Русская форма слова для числа: 1 отзыв, 2 отзыва, 5 отзывов.
     */
    public static String plural(
            long number,
            String one,
            String few,
            String many
    ) {

        long mod10 = Math.abs(number) % 10;
        long mod100 = Math.abs(number) % 100;

        if (mod10 == 1 && mod100 != 11) {
            return one;
        }

        if (mod10 >= 2 && mod10 <= 4
                && (mod100 < 12 || mod100 > 14)) {
            return few;
        }

        return many;
    }
}
