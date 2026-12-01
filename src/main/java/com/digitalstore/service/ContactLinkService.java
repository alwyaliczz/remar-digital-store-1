
package com.digitalstore.service;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.SiteSettings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Ссылки на менеджера для оплаченного заказа.
 *
 * <p>Ссылки берутся из настроек админки, а к каждой
 * добавляется уже набранное сообщение с номером заказа,
 * товаром и тарифом. Telegram понимает параметр
 * {@code text} для обычных аккаунтов: чат открывается
 * с черновиком сообщения.</p>
 */
@Service
public class ContactLinkService {

    private static final String MESSAGE_GREETING =
            "Здравствуйте!";

    private final SiteSettingsService settingsService;

    public ContactLinkService(
            SiteSettingsService settingsService
    ) {
        this.settingsService = settingsService;
    }

    // ==========================================
    // ССЫЛКИ ДЛЯ СТРАНИЦЫ ЗАКАЗА
    // ==========================================

    @Transactional(readOnly = true)
    public ContactLinks getLinks(Order order) {

        if (order == null) {
            return ContactLinks.empty();
        }

        String message = buildOrderMessage(order);

        SiteSettings settings = settingsService.getSettings();

        return new ContactLinks(
                buildChatUrl(settings.getTelegramUrl(), message),
                buildChatUrl(settings.getMaxUrl(), message),
                message
        );
    }

    /**
     * Текст, который покупатель отправляет менеджеру.
     */
    public String buildOrderMessage(Order order) {

        StringBuilder message = new StringBuilder(
                MESSAGE_GREETING
        );

        message.append("\n\nЗаказ: ")
                .append(nullToEmpty(order.getOrderNumber()));

        appendLine(message, "Товар", order.getProductName());
        appendLine(message, "Тариф", order.getVariantName());

        return message.toString();
    }

    // ==========================================
    // ПОСТРОЕНИЕ ССЫЛКИ
    // ==========================================

    /**
     * Добавляет к ссылке на чат параметр {@code text}.
     *
     * <p>Если ссылка пустая, ведёт не на http(s)
     * или уже содержит свой {@code text}, она остаётся
     * без изменений либо скрывается.</p>
     */
    static String buildChatUrl(
            String baseUrl,
            String message
    ) {

        if (baseUrl == null || message == null) {
            return null;
        }

        String url = baseUrl.trim();

        if (url.isEmpty() || !isHttpUrl(url)) {
            return null;
        }

        String fragment = "";

        int fragmentIndex = url.indexOf('#');

        if (fragmentIndex >= 0) {
            fragment = url.substring(fragmentIndex);
            url = url.substring(0, fragmentIndex);
        }

        if (hasTextParameter(url)) {
            return url + fragment;
        }

        String separator = url.indexOf('?') >= 0 ? "&" : "?";

        return url
                + separator
                + "text="
                + encode(message)
                + fragment;
    }

    private static boolean isHttpUrl(String url) {

        String lowerCase = url.toLowerCase(Locale.ROOT);

        return lowerCase.startsWith("http://")
                || lowerCase.startsWith("https://");
    }

    private static boolean hasTextParameter(String url) {

        int queryIndex = url.indexOf('?');

        if (queryIndex < 0) {
            return false;
        }

        String query = url.substring(queryIndex + 1);

        for (String parameter : query.split("&")) {

            int equalsIndex = parameter.indexOf('=');

            String name = equalsIndex >= 0
                    ? parameter.substring(0, equalsIndex)
                    : parameter;

            if ("text".equalsIgnoreCase(name)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Пробелы и переводы строк кодируются как %20 и %0A,
     * потому что «+» часть клиентов понимает буквально.
     */
    private static String encode(String value) {

        return URLEncoder
                .encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private static void appendLine(
            StringBuilder message,
            String label,
            String value
    ) {

        if (value == null || value.isBlank()) {
            return;
        }

        message.append('\n')
                .append(label)
                .append(": ")
                .append(value.trim());
    }

    private static String nullToEmpty(String value) {

        return value == null ? "" : value;
    }
}
