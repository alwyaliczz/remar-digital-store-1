package com.digitalstore.service;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProductReviewGeneratorTest {

    private static final LocalDateTime NOW =
            LocalDateTime.of(2026, 11, 30, 12, 0);

    private final ProductReviewGenerator generator =
            new ProductReviewGenerator("albion,альбион");

    @Test
    void excludesAlbionFromAutomaticSeeding() {

        Product product = product(1L, "Albion Online", 90);

        assertThat(generator.isSeedExcluded(product)).isTrue();
        assertThat(generator.autoSeedCount(product, 2, NOW))
                .isZero();

        Product russian = product(2L, "Альбион: подписка", 90);

        assertThat(generator.autoSeedCount(russian, 2, NOW))
                .isZero();
    }

    @Test
    void leavesSomeProductsWithoutReviewsAndSkipsNewCards() {

        int withoutReviews = 0;

        for (long id = 10; id < 100; id++) {

            int count = generator.autoSeedCount(
                    product(id, "Товар " + id, 90),
                    1,
                    NOW
            );

            if (count == 0) {
                withoutReviews++;
            }
        }

        assertThat(withoutReviews).isGreaterThan(0);

        assertThat(generator.autoSeedCount(
                product(5L, "Новый товар", 0),
                1,
                NOW
        )).isZero();
    }

    @Test
    void generatesUniqueTextsWithDifferentDatesAfterCreation() {

        Product product = product(1L, "ChatGPT", 90);

        List<ProductReviewGenerator.GeneratedReview> reviews =
                generator.generate(
                        product,
                        List.of(variant(1L, "Старт", "990")),
                        30,
                        Set.of(),
                        new Random(42),
                        NOW
                );

        assertThat(reviews).hasSize(30);

        Set<String> texts = new HashSet<>();
        Set<LocalDateTime> dates = new HashSet<>();

        for (ProductReviewGenerator.GeneratedReview review : reviews) {

            assertThat(review.rating()).isBetween(1, 5);
            assertThat(review.createdAt())
                    .isAfterOrEqualTo(product.getCreatedAt())
                    .isBeforeOrEqualTo(NOW);

            dates.add(review.createdAt());

            if (review.text() != null) {
                texts.add(review.text().toLowerCase(Locale.ROOT));
            }
        }

        assertThat(texts).hasSizeGreaterThan(15);
        assertThat(dates).hasSize(30);
        assertThat(reviews).anyMatch(review -> review.text() != null);
    }

    @Test
    void avoidsTextsThatAlreadyExistForProduct() {

        Product product = product(1L, "ChatGPT", 90);

        String existing = ReviewTextCatalog.FIVE_STAR[0];

        List<ProductReviewGenerator.GeneratedReview> reviews =
                generator.generate(
                        product,
                        List.of(variant(1L, "Старт", "990")),
                        10,
                        Set.of(existing),
                        new Random(7),
                        NOW
                );

        assertThat(reviews)
                .extracting(ProductReviewGenerator.GeneratedReview::text)
                .doesNotContain(existing);
    }

    @Test
    void catalogDoesNotContainForbiddenPriceComparison() {

        assertThat(ReviewTextCatalog.allTexts())
                .allSatisfy(text -> assertThat(
                        text.toLowerCase(Locale.ROOT)
                ).doesNotContain("дешевле"));

        assertThat(ReviewTextCatalog.allTexts())
                .doesNotHaveDuplicates();
    }

    private static Product product(
            Long id,
            String name,
            long createdDaysAgo
    ) {

        Product product = new Product();

        product.setId(id);
        product.setName(name);
        product.setSlug("product-" + id);
        product.setCreatedAt(NOW.minusDays(createdDaysAgo));

        return product;
    }

    private static ProductVariant variant(
            Long id,
            String name,
            String price
    ) {

        ProductVariant variant = new ProductVariant();

        variant.setId(id);
        variant.setName(name);
        variant.setPrice(new BigDecimal(price));
        variant.setActive(true);

        return variant;
    }
}
