package com.digitalstore.service;

import com.digitalstore.dto.AdminReviewForm;
import com.digitalstore.dto.ReviewForm;
import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.ReviewSource;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductReviewRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductReviewServiceTest {

    private ProductReviewRepository reviewRepository;
    private ProductRepository productRepository;
    private ProductVariantRepository variantRepository;
    private ProductReviewGenerator reviewGenerator;
    private ProductReviewService service;

    @BeforeEach
    void setUp() {

        reviewRepository = mock(ProductReviewRepository.class);
        productRepository = mock(ProductRepository.class);
        variantRepository = mock(ProductVariantRepository.class);
        reviewGenerator = mock(ProductReviewGenerator.class);

        service = new ProductReviewService(
                reviewRepository,
                productRepository,
                variantRepository,
                reviewGenerator
        );
    }

    @Test
    void storesVariantSnapshotAndNormalizesText() {

        Product product = product(1L);
        ProductVariant variant = variant(10L, "Pro 100");

        ReviewForm form = form(
                5,
                10L,
                "  всё   ок \n\n\n спасибо  "
        );

        when(reviewRepository.save(any(ProductReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProductReview review = service.addReview(
                product,
                form,
                List.of(variant)
        );

        assertThat(review.getProduct()).isSameAs(product);
        assertThat(review.getRating()).isEqualTo(5);
        assertThat(review.getVariantName()).isEqualTo("Pro 100");
        assertThat(review.getText())
                .isEqualTo("всё ок\n\nспасибо");
        assertThat(review.getPublished()).isTrue();
        assertThat(review.getSource()).isEqualTo(ReviewSource.CUSTOMER);
        assertThat(review.getCreatedAt()).isNotNull();
    }

    @Test
    void allowsReviewWithStarsOnly() {

        ProductVariant variant = variant(10L, "Старт");

        ReviewForm form = form(5, 10L, "   \n  ");

        when(reviewRepository.save(any(ProductReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProductReview review = service.addReview(
                product(1L),
                form,
                List.of(variant)
        );

        assertThat(review.getText()).isNull();
    }

    @Test
    void truncatesTooLongText() {

        ProductVariant variant = variant(10L, "Старт");

        ReviewForm form = form(5, 10L, "а".repeat(350));

        when(reviewRepository.save(any(ProductReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProductReview review = service.addReview(
                product(1L),
                form,
                List.of(variant)
        );

        assertThat(review.getText())
                .hasSize(ProductReviewService.MAX_TEXT_LENGTH);
    }

    @Test
    void rejectsRatingOutsideAllowedRange() {

        ProductVariant variant = variant(10L, "Старт");

        assertThatThrownBy(() -> service.addReview(
                product(1L),
                form(0, 10L, "текст"),
                List.of(variant)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Поставьте оценку от 1 до 5");

        assertThatThrownBy(() -> service.addReview(
                product(1L),
                form(6, 10L, "текст"),
                List.of(variant)
        ))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.addReview(
                product(1L),
                form(null, 10L, "текст"),
                List.of(variant)
        ))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsVariantThatIsNotActiveForProduct() {

        ProductVariant otherVariant = variant(11L, "Чужой тариф");

        assertThatThrownBy(() -> service.addReview(
                product(1L),
                form(5, 10L, "текст"),
                List.of(otherVariant)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Выбранный тариф недоступен");
    }

    @Test
    void rejectsReviewWithoutVariant() {

        assertThatThrownBy(() -> service.addReview(
                product(1L),
                form(5, null, "текст"),
                List.of(variant(10L, "Старт"))
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Выберите тариф");
    }

    // ==========================================
    // СВОДКА
    // ==========================================

    @Test
    void aggregatesSummariesAndFillsMissingProducts() {

        ProductReviewRepository.ReviewSummaryRow row =
                mock(ProductReviewRepository.ReviewSummaryRow.class);

        when(row.getProductId()).thenReturn(1L);
        when(row.getReviewCount()).thenReturn(5L);
        when(row.getRatingSum()).thenReturn(23L);

        when(reviewRepository.summarizeByProductIds(any()))
                .thenReturn(List.of(row));

        Map<Long, ReviewSummary> summaries =
                service.getSummaries(List.of(1L, 2L));

        assertThat(summaries.get(1L).getCount()).isEqualTo(5);
        assertThat(summaries.get(1L).getRatingSum()).isEqualTo(23);
        assertThat(summaries.get(2L)).isEqualTo(ReviewSummary.EMPTY);

        assertThat(service.getSummary(2L))
                .isEqualTo(ReviewSummary.EMPTY);
    }

    // ==========================================
    // АДМИНКА
    // ==========================================

    @Test
    void choosesAdminQueryForProductAndStatus() {

        Page<ProductReview> empty = Page.empty();

        when(reviewRepository
                .findByProductIdAndPublishedOrderByCreatedAtDescIdDesc(
                        eq(7L), eq(false), any(Pageable.class)
                )).thenReturn(empty);
        when(reviewRepository
                .findByProductIdOrderByCreatedAtDescIdDesc(
                        eq(7L), any(Pageable.class)
                )).thenReturn(empty);
        when(reviewRepository
                .findByPublishedOrderByCreatedAtDescIdDesc(
                        eq(true), any(Pageable.class)
                )).thenReturn(empty);
        when(reviewRepository.findAllByOrderByCreatedAtDescIdDesc(
                any(Pageable.class)
        )).thenReturn(empty);

        assertThat(service.getAdminReviews(7L, false, 0))
                .isSameAs(empty);
        assertThat(service.getAdminReviews(7L, null, 0))
                .isSameAs(empty);
        assertThat(service.getAdminReviews(null, true, 0))
                .isSameAs(empty);
        assertThat(service.getAdminReviews(null, null, 0))
                .isSameAs(empty);
    }

    @Test
    void sortsProductsByNameForAdminSelect() {

        Product chatGpt = product(1L);
        chatGpt.setName("ChatGPT");

        Product yandex = product(2L);
        yandex.setName("Яндекс");

        when(productRepository.findAllByOrderByIdDesc())
                .thenReturn(List.of(yandex, chatGpt));

        assertThat(service.getReviewProducts())
                .extracting(Product::getName)
                .containsExactly("ChatGPT", "Яндекс");
    }

    @Test
    void deletesExistingReview() {

        ProductReview review = new ProductReview();

        when(reviewRepository.findByIdWithProduct(5L))
                .thenReturn(Optional.of(review));

        service.deleteReview(5L);

        verify(reviewRepository).delete(review);
    }

    @Test
    void reportsMissingReviewWhenDeleting() {

        when(reviewRepository.findByIdWithProduct(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteReview(99L))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(
                                exception.getStatusCode()
                        ).isEqualTo(HttpStatus.NOT_FOUND)
                );
    }

    @Test
    void createsAdminReviewAsDraft() {

        Product product = product(1L);

        AdminReviewForm form = adminForm(
                5,
                "Старт",
                "  Всё   хорошо  ",
                LocalDateTime.now().minusDays(2),
                false
        );

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdOrderByIdAsc(1L))
                .thenReturn(List.of(variant(10L, "Старт")));

        when(reviewRepository.save(any(ProductReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProductReview review = service.createAdminReview(form);

        assertThat(review.getSource()).isEqualTo(ReviewSource.ADMIN);
        assertThat(review.getPublished()).isFalse();
        assertThat(review.getText()).isEqualTo("Всё хорошо");
        assertThat(review.getCreatedAt()).isEqualTo(
                form.getCreatedAt().withNano(0)
        );
    }

    @Test
    void rejectsAdminReviewDateBeforeProductCreation() {

        Product product = product(1L);

        AdminReviewForm form = adminForm(
                5,
                "Старт",
                "текст",
                product.getCreatedAt().minusDays(1),
                true
        );

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdOrderByIdAsc(1L))
                .thenReturn(List.of(variant(10L, "Старт")));

        assertThatThrownBy(() -> service.createAdminReview(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                        "Дата отзыва не может быть раньше создания карточки"
                );

        verify(reviewRepository, never()).save(any());
    }

    @Test
    void generatesOnlyDraftsFromGenerator() {

        Product product = product(1L);
        ProductVariant variant = variant(10L, "Старт");

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdAndActiveTrue(1L))
                .thenReturn(List.of(variant));

        when(reviewRepository.findTextsByProductId(1L))
                .thenReturn(List.of("всё ок"));

        when(reviewGenerator.generate(
                eq(product),
                eq(List.of(variant)),
                eq(2),
                any(),
                any()
        )).thenReturn(List.of(
                new ProductReviewGenerator.GeneratedReview(
                        5,
                        "Отличный сервис",
                        "Старт",
                        LocalDateTime.now().minusDays(3)
                ),
                new ProductReviewGenerator.GeneratedReview(
                        4,
                        "Хорошо, но ждал",
                        "Старт",
                        LocalDateTime.now().minusDays(1)
                )
        ));

        int created = service.generateDrafts(1L, 2);

        assertThat(created).isEqualTo(2);

        verify(reviewRepository).saveAll(any());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ ОБЪЕКТЫ
    // ==========================================

    private static Product product(Long id) {

        Product product = new Product();

        product.setId(id);
        product.setName("Товар");
        product.setSlug("product-" + id);
        product.setCreatedAt(LocalDateTime.now().minusDays(30));

        return product;
    }

    private static ProductVariant variant(
            Long id,
            String name
    ) {

        ProductVariant variant = new ProductVariant();

        variant.setId(id);
        variant.setName(name);
        variant.setPrice(new BigDecimal("990"));
        variant.setActive(true);

        return variant;
    }

    private static ReviewForm form(
            Integer rating,
            Long variantId,
            String text
    ) {

        ReviewForm form = new ReviewForm();

        form.setRating(rating);
        form.setVariantId(variantId);
        form.setText(text);

        return form;
    }

    private static AdminReviewForm adminForm(
            Integer rating,
            String variantName,
            String text,
            LocalDateTime createdAt,
            boolean published
    ) {

        AdminReviewForm form = new AdminReviewForm();

        form.setProductId(1L);
        form.setRating(rating);
        form.setVariantName(variantName);
        form.setText(text);
        form.setCreatedAt(createdAt);
        form.setPublished(published);

        return form;
    }
}
