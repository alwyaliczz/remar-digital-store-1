
package com.digitalstore.service;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.SiteSettings;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContactLinkServiceTest {

    private SiteSettingsService settingsService;
    private ContactLinkService contactLinkService;

    @BeforeEach
    void setUp() {

        settingsService = mock(SiteSettingsService.class);

        contactLinkService = new ContactLinkService(settingsService);
    }

    @Test
    void buildsMessageWithNumberProductAndVariant() {

        assertThat(contactLinkService.buildOrderMessage(paidOrder()))
                .isEqualTo(
                        "Здравствуйте!\n"
                                + "\n"
                                + "Заказ: DS-539E5F1D881B\n"
                                + "Товар: iMazing ключ активации\n"
                                + "Тариф: 1 устройство 1 год"
                );
    }

    @Test
    void skipsMissingProductAndVariant() {

        Order order = new Order();

        order.setOrderNumber("DS-000000000001");
        order.setProductName(" ");
        order.setVariantName(null);

        assertThat(contactLinkService.buildOrderMessage(order))
                .isEqualTo(
                        "Здравствуйте!\n"
                                + "\n"
                                + "Заказ: DS-000000000001"
                );
    }

    @Test
    void buildsEncodedLinksForTelegramAndMax() {

        when(settingsService.getSettings()).thenReturn(settings());

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.telegramUrl())
                .startsWith("https://t.me/remar_support?text=")
                .contains("%D0%97%D0%B4%D1%80%D0%B0%D0%B2%D1%81%D1%82%D0%B2%D1%83%D0%B9%D1%82%D0%B5")
                .contains("DS-539E5F1D881B")
                // Пустая строка после приветствия
                .contains("%0A%0A")
                .doesNotContain("+");

        assertThat(links.maxUrl())
                .startsWith("https://max.ru/remar?text=")
                .contains("iMazing");

        assertThat(links.message())
                .contains("Заказ: DS-539E5F1D881B");
    }

    @Test
    void keepsExistingQueryParameters() {

        SiteSettings settings = settings();
        settings.setTelegramUrl("https://t.me/remar_support?start=order");

        when(settingsService.getSettings()).thenReturn(settings);

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.telegramUrl())
                .startsWith("https://t.me/remar_support?start=order&text=");
    }

    @Test
    void doesNotDuplicateTextParameter() {

        SiteSettings settings = settings();
        settings.setMaxUrl("https://max.ru/remar?text=hello");

        when(settingsService.getSettings()).thenReturn(settings);

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.maxUrl())
                .isEqualTo("https://max.ru/remar?text=hello");
    }

    @Test
    void keepsFragmentAfterQuery() {

        SiteSettings settings = settings();
        settings.setTelegramUrl("https://t.me/remar_support#top");

        when(settingsService.getSettings()).thenReturn(settings);

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.telegramUrl())
                .startsWith("https://t.me/remar_support?text=")
                .endsWith("#top");
    }

    @Test
    void hidesLinksWhenSettingsAreEmpty() {

        when(settingsService.getSettings())
                .thenReturn(new SiteSettings());

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.telegramUrl()).isNull();
        assertThat(links.maxUrl()).isNull();
        assertThat(links.hasLinks()).isFalse();

        // Текст всё равно готов: его можно скопировать вручную
        assertThat(links.message())
                .contains("Заказ: DS-539E5F1D881B");
    }

    @Test
    void hidesLinkWithUnsafeScheme() {

        SiteSettings settings = new SiteSettings();
        settings.setTelegramUrl("javascript:alert(1)");
        settings.setMaxUrl("https://max.ru/remar");

        when(settingsService.getSettings()).thenReturn(settings);

        ContactLinks links = contactLinkService.getLinks(paidOrder());

        assertThat(links.telegramUrl()).isNull();
        assertThat(links.maxUrl()).isNotNull();
    }

    @Test
    void returnsEmptyLinksWithoutOrder() {

        ContactLinks links = contactLinkService.getLinks(null);

        assertThat(links.hasLinks()).isFalse();
        assertThat(links.message()).isNull();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static Order paidOrder() {

        Order order = new Order();

        order.setOrderNumber("DS-539E5F1D881B");
        order.setProductName("iMazing ключ активации");
        order.setVariantName("1 устройство 1 год");

        return order;
    }

    private static SiteSettings settings() {

        SiteSettings settings = new SiteSettings();

        settings.setTelegramUrl("https://t.me/remar_support");
        settings.setMaxUrl("https://max.ru/remar");

        return settings;
    }
}
