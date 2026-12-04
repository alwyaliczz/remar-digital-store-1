
package com.digitalstore.service;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.entity.SiteSettings;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Плашка об использовании cookie: текст из настроек, ссылка
 * на политику и экранирование.
 */
class CookieNoticeServiceTest {

    private SiteSettingsService siteSettingsService;
    private InfoPageService infoPageService;
    private CookieNoticeService cookieNoticeService;

    @BeforeEach
    void setUp() {

        siteSettingsService = mock(SiteSettingsService.class);
        infoPageService = mock(InfoPageService.class);

        cookieNoticeService = new CookieNoticeService(
                siteSettingsService,
                infoPageService
        );
    }

    @Test
    void returnsNullWhenNoticeIsDisabled() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(false, "Сайт использует cookie"));

        assertThat(cookieNoticeService.getNotice()).isNull();
    }

    @Test
    void returnsDefaultTextWithLinkToPublishedPolicy() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(true, null));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of(legalPage(1L, "privacy")));

        String html = cookieNoticeService.getNotice().html();

        assertThat(html).contains("Сайт использует cookie");
        assertThat(html).contains(
                "<a href=\"/legal/privacy\">"
                        + CookieNoticeService.POLICY_LABEL
                        + "</a>"
        );
        assertThat(html).doesNotContain(CookieNoticeService.POLICY_TOKEN);
    }

    @Test
    void returnsDefaultTextWhenConfiguredTextIsBlank() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(true, "   "));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of());

        assertThat(cookieNoticeService.getNotice().html())
                .isEqualTo(CookieNoticeService.buildHtml(
                        CookieNoticeService.DEFAULT_TEXT,
                        null
                ));
    }

    @Test
    void keepsPlainPolicyLabelWhenPolicyIsNotPublished() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(true, "Мы используем cookie. {policy}"));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of());

        String html = cookieNoticeService.getNotice().html();

        assertThat(html).isEqualTo(
                "Мы используем cookie. " + CookieNoticeService.POLICY_LABEL
        );
        assertThat(html).doesNotContain("<a href");
    }

    @Test
    void ignoresLegalPagesThatAreNotPrivacyPolicy() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(true, "Подробнее — {policy}"));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of(legalPage(2L, "terms")));

        assertThat(cookieNoticeService.getNotice().html())
                .isEqualTo("Подробнее — " + CookieNoticeService.POLICY_LABEL);
    }

    @Test
    void usesConfiguredTextAsIs() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(true, "Cookie нужны для оплаты."));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of(legalPage(1L, "privacy")));

        assertThat(cookieNoticeService.getNotice().html())
                .isEqualTo("Cookie нужны для оплаты.");
    }

    @Test
    void escapesConfiguredText() {

        when(siteSettingsService.getSettings())
                .thenReturn(settings(
                        true,
                        "Cookie <script>alert(1)</script> нужны"
                ));

        when(infoPageService.getPublishedLegalPages())
                .thenReturn(List.of(legalPage(1L, "privacy")));

        String html = cookieNoticeService.getNotice().html();

        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
    }

    @Test
    void escapesPolicyPathInsideLink() {

        String html = CookieNoticeService.buildHtml(
                "Подробнее — {policy}",
                "/legal/privacy\"><script>alert(1)</script>"
        );

        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;");
        assertThat(html).contains("Подробнее — <a href=\"/legal/privacy&quot;&gt;");
    }

    @Test
    void keepsCyrillicAndTypographyReadable() {

        assertThat(CookieNoticeService.escapeMarkup("Подробнее — в политике"))
                .isEqualTo("Подробнее — в политике");
    }

    @Test
    void escapesMarkupCharactersOnly() {

        assertThat(CookieNoticeService.escapeMarkup("<a href='x'>&\"</a>"))
                .isEqualTo("&lt;a href=&#39;x&#39;&gt;&amp;&quot;&lt;/a&gt;");
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static SiteSettings settings(
            boolean enabled,
            String text
    ) {

        SiteSettings settings = new SiteSettings();

        settings.setCookieNoticeEnabled(enabled);
        settings.setCookieNoticeText(text);

        return settings;
    }

    private static InfoPage legalPage(long id, String slug) {

        InfoPage page = new InfoPage();

        page.setId(id);
        page.setSection(InfoPageSection.LEGAL);
        page.setSlug(slug);
        page.setTitle("Документ " + slug);
        page.setStatus(InfoPageStatus.PUBLISHED);

        return page;
    }
}
