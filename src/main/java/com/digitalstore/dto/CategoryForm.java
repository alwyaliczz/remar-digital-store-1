
package com.digitalstore.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CategoryForm {

    @NotBlank(message = "Введите название категории")
    @Size(
            max = 100,
            message = "Название не должно превышать 100 символов"
    )
    private String name;

    @NotBlank(message = "Введите slug категории")
    @Size(
            max = 120,
            message = "Slug не должен превышать 120 символов"
    )
    @Pattern(
            regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
            message = "Используйте латинские буквы, цифры и дефисы"
    )
    private String slug;
}
