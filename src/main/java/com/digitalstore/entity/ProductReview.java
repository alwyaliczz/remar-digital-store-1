
package com.digitalstore.entity;

import com.digitalstore.enums.ReviewSource;
import com.digitalstore.util.RelativeDateFormatter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Анонимный отзыв покупателя.
 *
 * <p>Имя, email и фото не хранятся: только оценка, необязательный
 * текст, выбранный тариф и дата.</p>
 */
@Entity
@Table(name = "product_reviews")
@Getter
@Setter
@NoArgsConstructor
public class ProductReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    // Оценка от 1 до 5
    @Column(nullable = false)
    private Integer rating;

    // Текст отзыва необязателен
    @Column(name = "review_text", length = 300)
    private String text;

    // Название тарифа на момент отзыва
    @Column(name = "variant_name", nullable = false, length = 100)
    private String variantName;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // Черновик не показывается на витрине
    @Column(nullable = false)
    private Boolean published = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewSource source = ReviewSource.CUSTOMER;

    // Заполняется только для автоматически созданных отзывов
    @Column(name = "seed_key", length = 100)
    private String seedKey;

    @PrePersist
    void applyDefaults() {

        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (published == null) {
            published = true;
        }

        if (source == null) {
            source = ReviewSource.CUSTOMER;
        }
    }

    /**
     * Дата для карточки отзыва: «сегодня в 14:22», «вчера в 18:04»,
     * «28 ноября» или «28 ноября 2025».
     */
    public String getDateLabel() {
        return RelativeDateFormatter.format(createdAt);
    }

    /**
     * Полная дата для всплывающей подсказки.
     */
    public String getFullDateLabel() {
        return RelativeDateFormatter.formatFull(createdAt);
    }

    public String getSourceLabel() {

        return source == null
                ? "—"
                : source.getLabel();
    }
}
