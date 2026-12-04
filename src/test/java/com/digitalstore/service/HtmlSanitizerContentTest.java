package com.digitalstore.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Очистка текста информационных страниц.
 *
 * <p>Контент отличается от описания товара: ссылки в нём нужны,
 * но только безопасные. Опасные схемы и опасные теги удаляются,
 * а слишком длинный текст не обрезается молча — сервис сообщает
 * об ошибке.</p>
 */
class HtmlSanitizerContentTest {

    @Test
    void contentKeepsInternalLinks() {

        String html = HtmlSanitizer.sanitizeContent(
                "<p>Откройте <a href=\"/order-check\">проверку оплаты</a></p>"
        );

        assertTrue(html.contains("<a href=\"/order-check\" rel=\"noopener\">"));
        assertTrue(html.contains("проверку оплаты</a>"));
    }

    @Test
    void contentKeepsExternalLinks() {

        String html = HtmlSanitizer.sanitizeContent(
                "<p><a href=\"https://example.com/help\">Справка</a></p>"
        );

        assertTrue(html.contains(
                "<a href=\"https://example.com/help\" rel=\"noopener\">"
        ));
    }

    @Test
    void contentDropsDangerousSchemes() {

        String html = HtmlSanitizer.sanitizeContent(
                "<p><a href=\"javascript:alert(1)\">Клик</a></p>"
        );

        assertTrue(html.contains("<a>Клик</a>"));
        assertFalse(html.contains("javascript"));
        assertFalse(html.contains("href"));
    }

    @Test
    void contentDropsProtocolRelativeLinks() {

        String html = HtmlSanitizer.sanitizeContent(
                "<p><a href=\"//evil.example/steal\">Ссылка</a></p>"
        );

        assertFalse(html.contains("evil.example"));
        assertTrue(html.contains("<a>Ссылка</a>"));
    }

    @Test
    void contentRemovesScriptsAndStyles() {

        String html = HtmlSanitizer.sanitizeContent(
                "<p>Текст</p><script>alert(1)</script>"
                        + "<style>body{display:none}</style>"
        );

        assertTrue(html.contains("Текст"));
        assertFalse(html.contains("script"));
        assertFalse(html.contains("alert"));
        assertFalse(html.contains("display:none"));
    }

    @Test
    void contentRejectsTooLongText() {

        String longText = "а".repeat(60_001);

        assertThrows(
                IllegalArgumentException.class,
                () -> HtmlSanitizer.sanitizeContent(longText)
        );
    }

    @Test
    void productSanitizeStillStripsLinks() {

        String html = HtmlSanitizer.sanitize(
                "<p><a href=\"/order-check\">Проверка</a></p>"
        );

        assertFalse(html.contains("<a"));
        assertTrue(html.contains("Проверка"));
    }

    @Test
    void blankContentBecomesNull() {

        assertNull(HtmlSanitizer.sanitizeContent("   "));
    }

    @Test
    void linkValidationCoversAllowedAndForbiddenTargets() {

        assertTrue(HtmlSanitizer.isSafeLinkUrl("/help"));
        assertTrue(HtmlSanitizer.isSafeLinkUrl("#faq"));
        assertTrue(HtmlSanitizer.isSafeLinkUrl("https://remar.ru/help"));
        assertTrue(HtmlSanitizer.isSafeLinkUrl("http://remar.ru"));

        assertFalse(HtmlSanitizer.isSafeLinkUrl("//evil.example"));
        assertFalse(HtmlSanitizer.isSafeLinkUrl("javascript:alert(1)"));
        assertFalse(HtmlSanitizer.isSafeLinkUrl("https://exa mple.ru"));
        assertFalse(HtmlSanitizer.isSafeLinkUrl("#"));
    }

    @Test
    void normalizeLinkUrlTrimsAndRejectsUnsafeValues() {

        assertEquals(
                "/order-check",
                HtmlSanitizer.normalizeLinkUrl("  /order-check  ")
        );

        assertNull(HtmlSanitizer.normalizeLinkUrl("   "));

        assertThrows(
                IllegalArgumentException.class,
                () -> HtmlSanitizer.normalizeLinkUrl("javascript:alert(1)")
        );
    }
}
