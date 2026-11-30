
package com.digitalstore.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Форма анонимного отзыва.
 */
@Getter
@Setter
public class ReviewForm {

    // Оценка от 1 до 5
    private Integer rating;

    // Выбранный тариф
    private Long variantId;

    // Текст отзыва, необязателен
    private String text;

    // Ловушка для ботов: люди это поле не видят
    private String website;
}
