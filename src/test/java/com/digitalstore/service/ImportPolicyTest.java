
package com.digitalstore.service;

import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Товары за 50 ₽ и дешевле в каталог не переносятся: это пробные
 * тарифы продавца на день.
 */
class ImportPolicyTest {

    @Test
    void skipsProductsAtOrBelowFiftyRubles() {

        assertThat(ImportPolicy.isImportable(row("0.01"))).isFalse();
        assertThat(ImportPolicy.isImportable(row("1"))).isFalse();
        assertThat(ImportPolicy.isImportable(row("49.99"))).isFalse();
        assertThat(ImportPolicy.isImportable(row("50"))).isFalse();
        assertThat(ImportPolicy.isImportable(row("50.00"))).isFalse();
    }

    @Test
    void keepsProductsAboveFiftyRubles() {

        assertThat(ImportPolicy.isImportable(row("50.01"))).isTrue();
        assertThat(ImportPolicy.isImportable(row("51"))).isTrue();
        assertThat(ImportPolicy.isImportable(row("3990"))).isTrue();
    }

    @Test
    void skipsRowsWithoutPrice() {

        assertThat(ImportPolicy.isImportable(null)).isFalse();

        assertThat(ImportPolicy.isImportable(new YandexProduct(
                "sku",
                "Подписка ChatGPT Plus 1 месяц",
                List.of("https://cdn.example.com/1.jpg"),
                "<p>Описание подписки</p>",
                "досуг и развлечения / онлайн-подписки и карты оплаты",
                "OpenAI",
                null
        ))).isFalse();
    }

    @Test
    void filtersRowsKeepingTheirOrder() {

        List<YandexProduct> rows = List.of(
                row("3990"),
                row("1"),
                row("50"),
                row("15990")
        );

        assertThat(ImportPolicy.importable(rows))
                .extracting(YandexProduct::price)
                .containsExactly(
                        new BigDecimal("3990"),
                        new BigDecimal("15990")
                );

        assertThat(ImportPolicy.importable(null)).isEmpty();
    }

    private static YandexProduct row(String price) {

        return new YandexProduct(
                "sku",
                "Подписка ChatGPT Plus 1 месяц",
                List.of("https://cdn.example.com/1.jpg"),
                "<p>Описание подписки</p>",
                "досуг и развлечения / онлайн-подписки и карты оплаты",
                "OpenAI",
                new BigDecimal(price)
        );
    }
}
