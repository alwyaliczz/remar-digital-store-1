package com.digitalstore.service;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.SiteSettings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Плашка об использовании cookie.
 *
 * <p>Уведомление видят только новые посетители: решение
 * «Понятно» хранится в браузере, поэтому сервер не знает,
 * кому плашку показывать. Он отдаёт разметку и текст,
 * а показом занимается небольшой скрипт в шаблоне.</p>
 *
 * <p>Текст правится в админке. В нём допустим токен
 * {@code {policy}}: он заменяется ссылкой на политику
 * обработки данных. Если политику сняли с публикации,
 * токен остаётся названием документа без ссылки —
 * битой ссылки в плашке не будет.</p>
 */
@Service
public class CookieNoticeService {

    /** Адрес политики: документ раздела «Документы». */
    static final String PRIVACY_SLUG = "privacy";

    /** Токен, который заменяется ссылкой на политику. */
    static final String POLICY_TOKEN = "{policy}";

    /** Название политики внутри текста плашки. */
    static final String POLICY_LABEL =
            "«Политика обработки персональных данных»";

    /** Текст по умолчанию, если в админке он не заполнен. */
    static final String DEFAULT_TEXT =
            "Сайт использует cookie и сервисы веб-аналитики "
                    + "(Яндекс Метрика, VK Реклама), чтобы заказ "
                    + "оформлялся без ошибок, а статистика "
                    + "посещений считалась корректно. Подробнее — "
                    + "в разделе {policy}.";

    private final SiteSettingsService siteSettingsService;
    private final InfoPageService infoPageService;

    public CookieNoticeService(
            SiteSettingsService siteSettingsService,
            InfoPageService infoPageService
    ) {
        this.siteSettingsService = siteSettingsService;
        this.infoPageService = infoPageService;
    }

    /**
     * Уведомление для витрины или {@code null}, если плашка
     * выключена в настройках.
     */
    @Transactional(readOnly = true)
    public CookieNotice getNotice() {

        SiteSettings settings = siteSettingsService.getSettings();

        if (!settings.isCookieNoticeVisible()) {
            return null;
        }

        String text = settings.getCookieNoticeText();

        if (text == null || text.isBlank()) {
            text = DEFAULT_TEXT;
        }

        return new CookieNotice(buildHtml(text, privacyPath()));
    }

    // ==========================================
    // СБОРКА ТЕКСТА
    // ==========================================

    /**
     * Адрес опубликованной политики или {@code null}, если
     * документ ещё не опубликован.
     */
    private String privacyPath() {

        return infoPageService
                .getPublishedLegalPages()
                .stream()
                .filter(page -> PRIVACY_SLUG.equals(page.getSlug()))
                .map(InfoPage::getPublicPath)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * Разметка текста плашки: сам текст экранируется, токен
     * {@code {policy}} заменяется ссылкой на политику.
     */
    static String buildHtml(String rawText, String policyPath) {

        String escapedText = escapeMarkup(
                rawText == null ? DEFAULT_TEXT : rawText
        );

        String replacement;

        if (policyPath == null || policyPath.isBlank()) {
            replacement = POLICY_LABEL;
        } else {
            replacement = "<a href=\""
                    + escapeMarkup(policyPath)
                    + "\">"
                    + POLICY_LABEL
                    + "</a>";
        }

        return escapedText.replace(POLICY_TOKEN, replacement);
    }

    /**
     * Экранирование символов, значимых в разметке.
     *
     * <p>Меняются только они: кириллица и типографика
     * (тире, кавычки-ёлочки) остаются как есть, иначе
     * в исходном коде страницы появляются сотни
     * мнемоник, а текст плашки становится нечитаемым
     * при просмотре HTML.</p>
     */
    static String escapeMarkup(String value) {

        if (value == null || value.isEmpty()) {
            return "";
        }

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * Готовая плашка: разметка для шаблона.
     *
     * @param html экранированный текст со ссылкой на политику
     */
    public record CookieNotice(String html) {
    }
}
