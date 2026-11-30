
package com.digitalstore.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Пометка «В архиве» в выгрузке Маркета: архивные товары
 * не импортируются.
 */
class YandexXlsxParserTest {

    @Test
    void treatsYesPunctuationOfArchiveColumnAsArchived() {

        assertThat(YandexXlsxParser.isArchived("да")).isTrue();
        assertThat(YandexXlsxParser.isArchived("Да")).isTrue();
        assertThat(YandexXlsxParser.isArchived(" ДА ")).isTrue();
        assertThat(YandexXlsxParser.isArchived("yes")).isTrue();
        assertThat(YandexXlsxParser.isArchived("true")).isTrue();
        assertThat(YandexXlsxParser.isArchived("1")).isTrue();
        assertThat(YandexXlsxParser.isArchived("Архив")).isTrue();
        assertThat(YandexXlsxParser.isArchived("в архиве")).isTrue();
    }

    @Test
    void keepsProductsThatAreNotInArchive() {

        assertThat(YandexXlsxParser.isArchived(null)).isFalse();
        assertThat(YandexXlsxParser.isArchived("")).isFalse();
        assertThat(YandexXlsxParser.isArchived("   ")).isFalse();
        assertThat(YandexXlsxParser.isArchived("нет")).isFalse();
        assertThat(YandexXlsxParser.isArchived("Нет")).isFalse();
        assertThat(YandexXlsxParser.isArchived("no")).isFalse();
        assertThat(YandexXlsxParser.isArchived("false")).isFalse();
        assertThat(YandexXlsxParser.isArchived("0")).isFalse();

        // Подсказка Маркета во второй строке листа — не пометка.
        assertThat(YandexXlsxParser.isArchived(
                "Помещен ли товар в архив каталога"
        )).isFalse();
    }
}
