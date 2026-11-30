package com.digitalstore.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

/**
 * Форма создания и редактирования отзыва в админке.
 */
@Getter
@Setter
public class AdminReviewForm {

    // Товар обязателен только при создании отзыва
    private Long productId;

    @NotNull(message = "Поставьте оценку")
    @Min(value = 1, message = "Оценка должна быть от 1 до 5")
    @Max(value = 5, message = "Оценка должна быть от 1 до 5")
    private Integer rating = 5;

    @NotBlank(message = "Выберите тариф")
    @Size(max = 100, message = "Название тарифа слишком длинное")
    private String variantName;

    @Size(max = 300, message = "Текст отзыва не должен превышать 300 символов")
    private String text;

    @NotNull(message = "Укажите дату публикации")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime createdAt;

    // По умолчанию новый отзыв сразу публикуется.
    // Массовая генерация всегда создаёт черновики.
    private Boolean published = true;
}
