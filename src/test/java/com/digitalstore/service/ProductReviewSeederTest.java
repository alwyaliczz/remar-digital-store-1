package com.digitalstore.service;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductReviewRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductReviewSeederTest {

    private ProductRepository productRepository;
    private ProductVariantRepository variantRepository;
    private ProductReviewRepository reviewRepository;
    private ProductReviewGenerator generator;
    private ProductReviewSeeder seeder;

    @BeforeEach
    void setUp() {

        productRepository = mock(ProductRepository.class);
        variantRepository = mock(ProductVariantRepository.class);
        reviewRepository = mock(ProductReviewRepository.class);
        generator = mock(ProductReviewGenerator.class);

        seeder = new ProductReviewSeeder(
                productRepository,
                variantRepository,
                reviewRepository,
                generator
        );
    }

    @Test
    void seedsProductOnceAndMarksIt() {

        Product product = product(1L, "ChatGPT");
        ProductVariant variant = variant(10L);

        when(productRepository.findByReviewsSeededAtIsNullOrderByIdAsc())
                .thenReturn(List.of(product));
        when(productRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(product));
        when(variantRepository.findByProductIdAndActiveTrue(1L))
                .thenReturn(List.of(variant));
        when(reviewRepository.findTextsByProductId(1L))
                .thenReturn(List.of());
        when(generator.autoSeedCount(eq(product), eq(1), any()))
                .thenReturn(2);
        when(generator.generate(
                eq(product),
                eq(List.of(variant)),
                eq(2),
                any(),
                any(),
                any()
        )).thenReturn(List.of(
                new ProductReviewGenerator.GeneratedReview(
                        5,
                        "Отличный сервис",
                        "Старт",
                        LocalDateTime.now().minusDays(5)
                ),
                new ProductReviewGenerator.GeneratedReview(
                        5,
                        "Всё быстро",
                        "Старт",
                        LocalDateTime.now().minusDays(2)
                )
        ));

        seeder.seedMissingReviews();

        assertThat(product.getReviewsSeededAt()).isNotNull();

        verify(reviewRepository).saveAll(
                org.mockito.ArgumentMatchers.argThat(reviews -> {

                    List<ProductReview> saved = new java.util.ArrayList<>();

                    reviews.forEach(saved::add);

                    return saved.size() == 2
                            && saved.stream().allMatch(review ->
                                    Boolean.TRUE.equals(
                                            review.getPublished()
                                    )
                            )
                            && saved.stream().allMatch(review ->
                                    review.getSeedKey() != null
                            );
                })
        );
    }

    @Test
    void marksExcludedProductWithoutCreatingReviews() {

        Product product = product(1L, "Albion Online");

        when(productRepository.findByReviewsSeededAtIsNullOrderByIdAsc())
                .thenReturn(List.of(product));
        when(productRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(product));
        when(variantRepository.findByProductIdAndActiveTrue(1L))
                .thenReturn(List.of(variant(10L)));
        when(generator.autoSeedCount(eq(product), eq(1), any()))
                .thenReturn(0);

        seeder.seedMissingReviews();

        assertThat(product.getReviewsSeededAt()).isNotNull();

        verify(reviewRepository, never()).saveAll(any());
    }

    private static Product product(Long id, String name) {

        Product product = new Product();

        product.setId(id);
        product.setName(name);
        product.setSlug("product-" + id);
        product.setCreatedAt(LocalDateTime.now().minusDays(90));

        return product;
    }

    private static ProductVariant variant(Long id) {

        ProductVariant variant = new ProductVariant();

        variant.setId(id);
        variant.setName("Старт");
        variant.setPrice(new BigDecimal("990"));
        variant.setActive(true);

        return variant;
    }
}
