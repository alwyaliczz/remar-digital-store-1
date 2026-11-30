
package com.digitalstore.repository;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository
        extends JpaRepository<ProductReview, Long> {

    // Опубликованные отзывы одного товара
    @EntityGraph(attributePaths = {"product"})
    List<ProductReview> findByProductIdAndPublishedTrueOrderByCreatedAtDescIdDesc(
            Long productId
    );

    // Для формы редактирования: товар нужен вне транзакции
    @EntityGraph(attributePaths = {"product"})
    @Query("""
            SELECT r
            FROM ProductReview r
            WHERE r.id = :id
            """)
    Optional<ProductReview> findByIdWithProduct(@Param("id") Long id);

    // ==========================================
    // СПИСОК ДЛЯ АДМИНКИ
    // ==========================================

    @EntityGraph(attributePaths = {"product"})
    Page<ProductReview> findAllByOrderByCreatedAtDescIdDesc(
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"product"})
    Page<ProductReview> findByProductIdOrderByCreatedAtDescIdDesc(
            Long productId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"product"})
    Page<ProductReview> findByPublishedOrderByCreatedAtDescIdDesc(
            Boolean published,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"product"})
    Page<ProductReview>
    findByProductIdAndPublishedOrderByCreatedAtDescIdDesc(
            Long productId,
            Boolean published,
            Pageable pageable
    );

    long countByPublishedTrue();

    long countByPublishedFalse();

    /**
     * Все тексты товара, включая черновики. Нужны, чтобы
     * генератор не повторял уже существующие формулировки.
     */
    @Query("""
            SELECT r.text
            FROM ProductReview r
            WHERE r.product.id = :productId
              AND r.text IS NOT NULL
            """)
    List<String> findTextsByProductId(
            @Param("productId") Long productId
    );

    /**
     * Средний рейтинг и количество опубликованных отзывов
     * по товарам. Один запрос вместо запросов по каждой карточке.
     */
    @Query("""
            SELECT r.product.id AS productId,
                   COUNT(r) AS reviewCount,
                   COALESCE(SUM(r.rating), 0) AS ratingSum
            FROM ProductReview r
            WHERE r.product.id IN :productIds
              AND r.published = true
            GROUP BY r.product.id
            """)
    List<ReviewSummaryRow> summarizeByProductIds(
            @Param("productIds") Collection<Long> productIds
    );

    /**
     * Товары, у которых есть хотя бы один опубликованный отзыв.
     */
    @Query("""
            SELECT DISTINCT r.product
            FROM ProductReview r
            WHERE r.published = true
            """)
    List<Product> findProductsWithReviews();

    interface ReviewSummaryRow {

        Long getProductId();

        Long getReviewCount();

        Long getRatingSum();
    }
}
