
package com.digitalstore.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Настройки витрины.
 *
 * <p>Таблица содержит ровно одну строку (id = 1). Сейчас это
 * рабочие аккаунты компании в мессенджерах: они показываются
 * покупателю кнопками на странице оплаченного заказа.</p>
 */
@Entity
@Table(name = "site_settings")
@Getter
@Setter
@NoArgsConstructor
public class SiteSettings {

    /** Единственная строка настроек. */
    public static final Integer SETTINGS_ID = 1;

    @Id
    private Integer id;

    // Ссылка на чат с менеджером в Telegram
    @Column(name = "telegram_url", length = 255)
    private String telegramUrl;

    // Ссылка на чат с менеджером в MAX
    @Column(name = "max_url", length = 255)
    private String maxUrl;

    // Год, с которого магазин работает. Необязателен:
    // показываем только подтверждённый факт.
    @Column(name = "since_year")
    private Integer sinceYear;

    // Сколько заказов выполнено. Необязателен: пустое
    // значение скрывает строку на витрине.
    @Column(name = "completed_orders")
    private Integer completedOrders;

    // Показывать ли плашку об использовании cookie.
    @Column(name = "cookie_notice_enabled", nullable = false)
    private Boolean cookieNoticeEnabled;

    // Текст плашки: обычный текст, токен {policy} заменяется
    // ссылкой на политику обработки данных.
    @Column(name = "cookie_notice_text", length = 600)
    private String cookieNoticeText;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Есть ли подтверждённые факты для страницы «О магазине». */
    public boolean isCompanyFactsPresent() {

        return sinceYear != null || completedOrders != null;
    }

    /** Показывать ли покупателю уведомление о cookie. */
    public boolean isCookieNoticeVisible() {

        return Boolean.TRUE.equals(cookieNoticeEnabled);
    }
}
