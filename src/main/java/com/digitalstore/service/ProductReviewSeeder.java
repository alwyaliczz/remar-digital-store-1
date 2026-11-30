package com.digitalstore.service;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.ReviewSource;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductReviewRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Однократное заполнение отзывов для товаров, которые уже
 * существуют в базе.
 *
 * <p>Отметка {@code reviewsSeededAt} у товара не даёт создать
 * отзывы повторно после того, как администратор удалил их вручную.</p>
 */
@Service
public class ProductReviewSeeder {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductReviewRepository reviewRepository;
    private final ProductReviewGenerator reviewGenerator;

    public ProductReviewSeeder(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductReviewRepository reviewRepository,
            ProductReviewGenerator reviewGenerator
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.reviewRepository = reviewRepository;
        this.reviewGenerator = reviewGenerator;
    }

    /**
     * Проходит по товарам без отметки о заполнении. Для каждого
     * товара блокируется строка, чтобы два экземпляра приложения
     * не создали одинаковый набор отзывов.
     */
    @Transactional
    public void seedMissingReviews() {

        LocalDateTime now = LocalDateTime.now().withNano(0);

        List<Product> candidates = productRepository
                .findByReviewsSeededAtIsNullOrderByIdAsc();

        for (Product candidate : candidates) {

            Product product = productRepository
                    .findByIdForUpdate(candidate.getId())
                    .orElse(null);

            if (product == null || product.getReviewsSeededAt() != null) {
                continue;
            }

            List<ProductVariant> variants = variantRepository
                    .findByProductIdAndActiveTrue(product.getId());

            int count = reviewGenerator.autoSeedCount(
                    product,
                    variants.size(),
                    now
            );

            if (count > 0) {
                seedProduct(product, variants, count, now);
            }

            product.setReviewsSeededAt(now);
        }
    }

    private void seedProduct(
            Product product,
            List<ProductVariant> variants,
            int count,
            LocalDateTime now
    ) {

        Set<String> existingTexts = new HashSet<>(
                reviewRepository.findTextsByProductId(product.getId())
        );

        Random random = new Random(
                31L * product.getId() + 7L
        );

        List<ProductReviewGenerator.GeneratedReview> generated =
                reviewGenerator.generate(
                        product,
                        variants,
                        count,
                        existingTexts,
                        random,
                        now
                );

        List<ProductReview> reviews = new ArrayList<>(generated.size());

        for (int index = 0; index < generated.size(); index++) {

            ProductReviewGenerator.GeneratedReview item =
                    generated.get(index);

            ProductReview review = new ProductReview();

            review.setProduct(product);
            review.setRating(item.rating());
            review.setText(
                    ProductReviewService.normalizeText(item.text())
            );
            review.setVariantName(item.variantName());
            review.setCreatedAt(item.createdAt());
            review.setPublished(true);
            review.setSource(ReviewSource.GENERATED);
            review.setSeedKey(
                    "seed-" + product.getId() + "-" + index
            );

            reviews.add(review);
        }

        reviewRepository.saveAll(reviews);
    }
}
