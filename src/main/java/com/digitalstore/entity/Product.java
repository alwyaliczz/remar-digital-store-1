

package com.digitalstore.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Категория товара
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    // Название товара
    @Column(nullable = false)
    private String name;

    // Уникальный URL товара
    @Column(nullable = false, unique = true)
    private String slug;

    // Краткое описание
    @Column(columnDefinition = "TEXT")
    private String description;

    // Путь к главному изображению
    @Column(name = "image_url", length = 500)
    private String imageUrl;

    // Галерея товара.
    // Первое изображение (минимальный sortOrder) — главное.
    @OneToMany(
            mappedBy = "product",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("sortOrder ASC, id ASC")
    private List<ProductImage> images = new ArrayList<>();

    // Доступность товара для покупки
    @Column(nullable = false)
    private Boolean active = true;

    // Подробное описание с форматированием
    @Column(name = "description_content", columnDefinition = "TEXT")
    private String descriptionContent;

    // SEO-заголовок
    @Column(name = "seo_title", length = 255)
    private String seoTitle;

    // SEO-описание
    @Column(name = "seo_description", length = 500)
    private String seoDescription;

    // Опубликован ли товар
    @Column(nullable = false)
    private Boolean published = false;

    // Товар входит в ручную подборку «Хит продаж»
    @Column(nullable = false)
    private Boolean bestseller = false;

    // Порядок вывода в подборке «Хит продаж».
    // Меньшее значение показывается раньше.
    @Column(name = "bestseller_order", nullable = false)
    private Integer bestsellerOrder = 10;

    // Дата создания
    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private LocalDateTime createdAt;

    // Дата последнего изменения
    @Column(
            name = "updated_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private LocalDateTime updatedAt;

    // Когда для товара выполнялась первичная генерация отзывов
    @Column(name = "reviews_seeded_at")
    private LocalDateTime reviewsSeededAt;
}
