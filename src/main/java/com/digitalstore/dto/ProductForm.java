
package com.digitalstore.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductForm {

    @NotBlank(message = "Введите название товара")
    @Size(max = 255)
    private String name;

    @NotBlank(message = "Введите slug")
    @Pattern(
            regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
            message = "Slug может содержать латинские буквы, цифры и дефисы"
    )
    @Size(max = 255)
    private String slug;

    @NotNull(message = "Выберите категорию")
    private Long categoryId;

    @Size(max = 2000)
    private String description;

    @Size(
            max = 30000,
            message = "Подробное описание слишком длинное"
    )
    private String descriptionContent;

    // SEO-заголовок
    @Size(
            max = 255,
            message = "SEO-заголовок не должен превышать 255 символов"
    )
    private String seoTitle;

    // SEO-описание
    @Size(
            max = 500,
            message = "SEO-описание не должно превышать 500 символов"
    )
    private String seoDescription;
}
