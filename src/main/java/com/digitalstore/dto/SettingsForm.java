
package com.digitalstore.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма настроек в админке: рабочие аккаунты компании
 * в мессенджерах.
 *
 * <p>Оба поля необязательны. Пустая ссылка означает,
 * что кнопка мессенджера покупателю не показывается.</p>
 */
@Getter
@Setter
public class SettingsForm {

    @Size(
            max = 255,
            message = "Ссылка не должна превышать 255 символов"
    )
    @Pattern(
            regexp = "(?i)^\\s*$|^\\s*https?://\\S+\\s*$",
            message = "Ссылка должна начинаться с http:// или https://"
    )
    private String telegramUrl;

    @Size(
            max = 255,
            message = "Ссылка не должна превышать 255 символов"
    )
    @Pattern(
            regexp = "(?i)^\\s*$|^\\s*https?://\\S+\\s*$",
            message = "Ссылка должна начинаться с http:// или https://"
    )
    private String maxUrl;

    /**
     * Год, с которого магазин работает. Необязателен:
     * показываем на витрине только подтверждённый факт.
     */
    @Min(value = 2000, message = "Год не раньше 2000")
    @Max(value = 2100, message = "Год не позже 2100")
    private Integer sinceYear;

    /** Сколько заказов выполнено. Необязательный факт. */
    @Min(value = 0, message = "Количество заказов не может быть отрицательным")
    @Max(value = 10_000_000, message = "Слишком большое число заказов")
    private Integer completedOrders;

    /**
     * Показывать ли плашку об использовании cookie.
     * Флажок не отмечен — плашки на витрине нет.
     */
    private Boolean cookieNoticeEnabled = Boolean.TRUE;

    /**
     * Текст плашки. Токен {@code {policy}} в тексте
     * заменяется ссылкой на политику обработки данных.
     */
    @Size(
            max = 600,
            message = "Текст уведомления не должен превышать 600 символов"
    )
    private String cookieNoticeText;
}
