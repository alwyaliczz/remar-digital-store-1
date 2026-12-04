package com.digitalstore.dto;

import com.digitalstore.entity.InfoPageSection;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма информационной страницы в админке.
 *
 * <p>Публикация вынесена в отдельное действие: страницу нельзя
 * опубликовать без описания и хотя бы одного видимого блока,
 * иначе в поиск попадает пустая страница.</p>
 */
@Getter
@Setter
public class InfoPageForm {

    @NotNull(message = "Выберите раздел")
    private InfoPageSection section = InfoPageSection.HELP;

    @NotBlank(message = "Укажите адрес страницы")
    @Size(
            max = 120,
            message = "Адрес не должен превышать 120 символов"
    )
    @Pattern(
            regexp = "[a-z0-9]+(-[a-z0-9]+)*",
            message = "Латинские буквы, цифры и дефисы без пробелов"
    )
    private String slug;

    @NotBlank(message = "Укажите заголовок")
    @Size(
            max = 200,
            message = "Заголовок не должен превышать 200 символов"
    )
    private String title;

    @Size(
            max = 300,
            message = "Краткое описание не должно превышать 300 символов"
    )
    private String summary;

    @Size(
            max = 200,
            message = "SEO-заголовок не должен превышать 200 символов"
    )
    private String seoTitle;

    @Size(
            max = 300,
            message = "SEO-описание не должно превышать 300 символов"
    )
    private String seoDescription;

    @Min(value = 0, message = "Порядок не может быть отрицательным")
    @Max(value = 999, message = "Порядок не больше 999")
    private Integer sortOrder = 0;
}
