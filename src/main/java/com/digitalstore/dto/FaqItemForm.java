package com.digitalstore.dto;

import com.digitalstore.entity.FaqGroup;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма вопроса и ответа.
 */
@Getter
@Setter
public class FaqItemForm {

    @NotNull(message = "Выберите тему вопроса")
    private FaqGroup group = FaqGroup.OTHER;

    @NotBlank(message = "Укажите вопрос")
    @Size(
            max = 300,
            message = "Вопрос не должен превышать 300 символов"
    )
    private String question;

    @NotBlank(message = "Заполните ответ")
    @Size(
            max = 20000,
            message = "Ответ не должен превышать 20000 символов"
    )
    private String answerHtml;

    @Min(value = 0, message = "Порядок не может быть отрицательным")
    @Max(value = 999, message = "Порядок не больше 999")
    private Integer sortOrder = 0;

    private boolean published = true;
}
