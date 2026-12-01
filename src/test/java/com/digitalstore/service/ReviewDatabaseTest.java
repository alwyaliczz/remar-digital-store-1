package com.digitalstore.service;

import com.digitalstore.dto.ReviewForm;
import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductReviewRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
@Transactional
class ReviewDatabaseTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private ProductReviewRepository reviewRepository;

    @Autowired
    private ProductReviewService reviewService;

    @Test
    void storesDraftsAndReturnsOnlyPublishedReviews() {

        String unique = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        Category category = new Category();

        category.setName("Категория отзывов " + unique);
        category.setSlug("review-category-" + unique);
        category = categoryRepository.saveAndFlush(category);

        Product product = new Product();

        product.setName("Товар отзывов " + unique);
        product.setSlug("review-product-" + unique);
        product.setDescription("Описание");
        product.setCategory(category);
        product.setPublished(true);
        product.setActive(true);
        product = productRepository.saveAndFlush(product);

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName("Старт");
        variant.setPrice(new BigDecimal("990"));
        variant.setActive(true);
        variant = variantRepository.saveAndFlush(variant);

        ReviewForm form = new ReviewForm();

        form.setRating(5);
        form.setVariantId(variant.getId());
        form.setText("Опубликованный отзыв");

        ProductReview published = reviewService.addReview(
                product,
                form,
                List.of(variant)
        );

        int drafts = reviewService.generateDrafts(
                product.getId(),
                2
        );

        reviewRepository.flush();

        assertThat(drafts).isEqualTo(2);

        assertThat(reviewService.getProductReviews(product.getId()))
                .extracting(ProductReview::getId)
                .containsExactly(published.getId());

        ReviewSummary summary = reviewService.getSummary(product.getId());

        assertThat(summary.getCount()).isEqualTo(1);
        assertThat(summary.getRatingSum()).isEqualTo(5);

        Page<ProductReview> all = reviewService.getAdminReviews(
                product.getId(),
                null,
                0
        );

        assertThat(all.getTotalElements()).isEqualTo(3);

        ProductReview draft = all.getContent().stream()
                .filter(review -> !Boolean.TRUE.equals(
                        review.getPublished()
                ))
                .findFirst()
                .orElseThrow();

        reviewService.setPublished(draft.getId(), true);
        reviewRepository.flush();

        assertThat(reviewService.getSummary(product.getId()).getCount())
                .isEqualTo(2);
    }
}
