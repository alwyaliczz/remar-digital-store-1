package com.digitalstore.dto;

import com.digitalstore.entity.InfoBlockType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма блока информационной страницы.
 *
 * <p>Адрес кнопки проверяется отдельно: он попадает в
 * {@code href}, поэтому разрешены только http(s)-ссылки,
 * внутренние пути и якоря.</p>
 */
@Getter
@Setter
public class InfoBlockForm {

    @NotNull(message = "Выберите вид блока")
    private InfoBlockType blockType = InfoBlockType.TEXT;

    @Size(
            max = 200,
            message = "Подзаголовок не должен превышать 200 символов"
    )
    private String heading;

    @NotBlank(message = "Заполните текст блока")
    @Size(
            max = 60000,
            message = "Текст блока слишком длинный"
    )
    private String body;

    @Size(
            max = 120,
            message = "Подпись кнопки не должна превышать 120 символов"
    )
    private String linkLabel;

    @Size(
            max = 300,
            message = "Ссылка не должна превышать 300 символов"
    )
    private String linkUrl;

    @Min(value = 0, message = "Порядок не может быть отрицательным")
    @Max(value = 999, message = "Порядок не больше 999")
    private Integer sortOrder = 0;

    private boolean visible = true;
}
