package com.digitalstore.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма ссылки на маркетплейс.
 *
 * <p>Ссылка обязательна: без реальной страницы продавца
 * карточка вводила бы покупателя в заблуждение, а разметка
 * {@code sameAs} ссылалась бы на чужой магазин.</p>
 */
@Getter
@Setter
public class MarketplaceLinkForm {

    @NotBlank(message = "Укажите название площадки")
    @Size(
            max = 100,
            message = "Название не должно превышать 100 символов"
    )
    private String name;

    @NotBlank(message = "Укажите ссылку на магазин")
    @Size(
            max = 300,
            message = "Ссылка не должна превышать 300 символов"
    )
    @Pattern(
            regexp = "(?i)^https?://\\S+$",
            message = "Ссылка должна начинаться с http:// или https://"
    )
    private String url;

    @Size(
            max = 200,
            message = "Пометка не должна превышать 200 символов"
    )
    private String note;

    @Min(value = 0, message = "Порядок не может быть отрицательным")
    @Max(value = 999, message = "Порядок не больше 999")
    private Integer sortOrder = 0;

    private boolean visible = true;
}
