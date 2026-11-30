package com.digitalstore.service;

import com.digitalstore.service.ProductCopyFactory.Copy;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ProductCopyFactoryTest {

    @Test
    void describesKeyActivationInsteadOfGameCurrency() {

        Copy copy = ProductCopyFactory.build(
                "iMazing ключ активации",
                "Игры / Игровая валюта",
                "iMazing",
                new BigDecimal("4590"),
                true,
                "<p>iMazing — полный контроль над вашим iPhone "
                        + "и iPad.</p>"
                        + "<p>Перенос данных с компьютера , которая "
                        + "работает без iTunes.</p>",
                "Программы"
        );

        assertThat(copy.shortDescription())
                .isEqualTo("Ключ активации «iMazing» — полный контроль "
                        + "над вашим iPhone и iPad.");

        assertThat(copy.seoTitle())
                .isEqualTo("Купить iMazing ключ активации в REMAR");

        assertThat(copy.seoDescription())
                .isEqualTo("Ключ активации «iMazing» — от 4 590 ₽. "
                        + "Полный контроль над вашим iPhone и iPad. "
                        + "Купить в каталоге «Программы».");
    }

    @Test
    void putsSubscriptionIntoAccusativeAfterBuy() {

        Copy copy = ProductCopyFactory.build(
                "Подписка Kling Ai",
                "Услуги и развлечения / Онлайн-подписки",
                "Kling Ai",
                new BigDecimal("1899"),
                true,
                "<p>Kling Ai — это ваш личный ИИ-видеорежиссер "
                        + "с доступом к новейшим технологиям.</p>",
                "Подписки"
        );

        assertThat(copy.seoTitle())
                .isEqualTo("Купить подписку Kling Ai в REMAR");

        assertThat(copy.shortDescription())
                .isEqualTo("Подписка на сервис «Kling Ai» — ваш личный "
                        + "ИИ-видеорежиссер с доступом "
                        + "к новейшим технологиям.");
    }

    @Test
    void keepsTopUpAndSubscriptionTypesApart() {

        Copy topUp = ProductCopyFactory.build(
                "Пополнение подписки Kling Ai",
                "Услуги и развлечения / Онлайн-подписки",
                "Kling Ai",
                new BigDecimal("1999"),
                true,
                "<p>МЫ онлайн и готовы предоставить кредиты!</p>"
                        + "<p>Кредиты подходят для генерации видео "
                        + "в любом разрешении.</p>",
                "Подписки"
        );

        assertThat(topUp.seoTitle())
                .isEqualTo("Купить пополнение подписки Kling Ai в REMAR");

        assertThat(topUp.shortDescription())
                .isEqualTo("Пополнение подписки «Kling Ai» — кредиты "
                        + "подходят для генерации видео "
                        + "в любом разрешении.");
    }

    @Test
    void cleansParenthesesAndSpacesOfDescription() {

        Copy copy = ProductCopyFactory.build(
                "Ключ активации FabFilter One",
                "Услуги и развлечения / Онлайн-подписки",
                "FabFilter",
                new BigDecimal("1990"),
                true,
                "<p>Плагин (версия 4) эмулирует аналоговый "
                        + "фильтр и подходит для любых задач.</p>",
                "Программы"
        );

        assertThat(copy.shortDescription())
                .isEqualTo("Ключ активации «FabFilter» — плагин "
                        + "эмулирует аналоговый фильтр и подходит "
                        + "для любых задач.");

        assertThat(copy.seoTitle())
                .isEqualTo("Купить ключ активации FabFilter One в REMAR");
    }

    @Test
    void endsSeoDescriptionWithDot() {

        Copy copy = ProductCopyFactory.build(
                "Подписка Kling Ai",
                "Услуги и развлечения / Онлайн-подписки",
                "Kling Ai",
                new BigDecimal("1899"),
                false,
                "<p>Kling Ai — это ваш личный ИИ-видеорежиссер "
                        + "с доступом к новейшим технологиям</p>",
                "Подписки"
        );

        assertThat(copy.seoDescription())
                .endsWith("Купить в каталоге «Подписки».");
    }
}
