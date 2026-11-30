
package com.digitalstore.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Getter
@Setter
public class ProductForm {

    // Изображение товара.
    // Файл приходит вместе с остальными полями формы,
    // поэтому ошибки загрузки показываются рядом с полем,
    // а не отдельной страницей ошибки.

    private MultipartFile image;

    // Галерея: можно загрузить несколько изображений сразу.
    // Первый файл становится главным, если у товара ещё нет фото.
    private MultipartFile[] images;

    // Отметка «удалить изображение» в галерее товара
    private List<Long> removeImageIds;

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

    // Показывать товар в блоке «Хит продаж»
    private Boolean bestseller = false;

    // Порядок вывода в блоке «Хит продаж»
    @Min(
            value = 1,
            message = "Порядок хита должен быть не меньше 1"
    )
    @Max(
            value = 999,
            message = "Порядок хита должен быть не больше 999"
    )
    private Integer bestsellerOrder = 10;
}
