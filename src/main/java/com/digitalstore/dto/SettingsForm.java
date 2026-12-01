
package com.digitalstore.dto;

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
}
