
package com.digitalstore.dto;

/**
 * Готовые ссылки на менеджера для оплаченного заказа.
 *
 * <p>Ссылки уже содержат текст заказа в параметре text,
 * поэтому мессенджер открывает чат с набранным сообщением.
 * {@code null} означает, что кнопку показывать не нужно.</p>
 */
public record ContactLinks(
        String telegramUrl,
        String maxUrl,
        String message
) {

    public static ContactLinks empty() {
        return new ContactLinks(null, null, null);
    }

    public boolean hasLinks() {
        return telegramUrl != null || maxUrl != null;
    }
}
