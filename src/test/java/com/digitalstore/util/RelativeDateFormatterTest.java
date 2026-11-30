package com.digitalstore.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class RelativeDateFormatterTest {

    private static final LocalDateTime NOW =
            LocalDateTime.of(2026, 11, 30, 12, 0);

    @Test
    void formatsTodayAndYesterdayWithTime() {

        assertThat(RelativeDateFormatter.format(
                LocalDateTime.of(2026, 11, 30, 9, 5),
                NOW
        )).isEqualTo("сегодня в 09:05");

        assertThat(RelativeDateFormatter.format(
                LocalDateTime.of(2026, 11, 29, 18, 4),
                NOW
        )).isEqualTo("вчера в 18:04");
    }

    @Test
    void formatsDateWithoutYearForCurrentYear() {

        assertThat(RelativeDateFormatter.format(
                LocalDateTime.of(2026, 11, 28, 10, 0),
                NOW
        )).isEqualTo("28 ноября");

        assertThat(RelativeDateFormatter.format(
                LocalDateTime.of(2026, 1, 5, 10, 0),
                NOW
        )).isEqualTo("5 января");
    }

    @Test
    void formatsDateWithYearForOtherYears() {

        assertThat(RelativeDateFormatter.format(
                LocalDateTime.of(2025, 12, 31, 23, 59),
                NOW
        )).isEqualTo("31 декабря 2025");
    }

    @Test
    void handlesEmptyDate() {

        assertThat(RelativeDateFormatter.format(null, NOW))
                .isEmpty();

        assertThat(RelativeDateFormatter.formatFull(null))
                .isEmpty();
    }

    @Test
    void formatsFullDateForTooltip() {

        assertThat(RelativeDateFormatter.formatFull(
                LocalDateTime.of(2026, 11, 28, 10, 7)
        )).isEqualTo("28.11.2026 10:07");
    }

    @Test
    void usesCorrectPluralForm() {

        assertThat(RelativeDateFormatter.plural(
                1, "отзыв", "отзыва", "отзывов"
        )).isEqualTo("отзыв");

        assertThat(RelativeDateFormatter.plural(
                2, "отзыв", "отзыва", "отзывов"
        )).isEqualTo("отзыва");

        assertThat(RelativeDateFormatter.plural(
                5, "отзыв", "отзыва", "отзывов"
        )).isEqualTo("отзывов");

        assertThat(RelativeDateFormatter.plural(
                11, "отзыв", "отзыва", "отзывов"
        )).isEqualTo("отзывов");

        assertThat(RelativeDateFormatter.plural(
                21, "отзыв", "отзыва", "отзывов"
        )).isEqualTo("отзыв");
    }
}
